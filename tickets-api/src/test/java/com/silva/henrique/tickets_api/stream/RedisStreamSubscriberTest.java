package com.silva.henrique.tickets_api.stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.stream.StreamListener;
import org.springframework.data.redis.stream.StreamMessageListenerContainer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RedisStreamSubscriberTest {

    @Mock
    private StreamMessageListenerContainer<String, MapRecord<String, String, String>> container;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private StreamOperations<String, Object, Object> streamOperations;

    private RedisStreamSubscriber subscriber() {
        lenient().when(redisTemplate.opsForStream()).thenReturn(streamOperations);
        return new RedisStreamSubscriber(container, redisTemplate);
    }

    @Test
    void subscribe_criaGrupoEAssinaOStream() {
        subscriber().subscribe("stream:x", "group-1", payload -> { });

        verify(streamOperations).createGroup(eq("stream:x"), eq(ReadOffset.from("0")), eq("group-1"));
        verify(container).receive(any(Consumer.class), any(StreamOffset.class), any(StreamListener.class));
    }

    @Test
    void subscribe_grupoJaExiste_ignoraErroBusygroupSemPropagar() {
        when(streamOperations.createGroup(any(), any(), any()))
                .thenThrow(new RuntimeException("BUSYGROUP Consumer Group name already exists"));

        subscriber().subscribe("stream:x", "group-1", payload -> { });

        verify(container).receive(any(Consumer.class), any(StreamOffset.class), any(StreamListener.class));
    }

    @Test
    void subscribe_busygroupNumaCausaAninhada_ignoraSemPropagar() {
        // caso real observado em produção: RedisSystemException("Error in execution") envolvendo
        // RedisBusyException("BUSYGROUP ...") — a mensagem externa não contém "BUSYGROUP"
        RuntimeException nested = new RuntimeException("Error in execution",
                new RuntimeException("BUSYGROUP Consumer Group name already exists"));
        when(streamOperations.createGroup(any(), any(), any())).thenThrow(nested);

        subscriber().subscribe("stream:x", "group-1", payload -> { });

        verify(container).receive(any(Consumer.class), any(StreamOffset.class), any(StreamListener.class));
    }

    @Test
    void subscribe_erroDiferenteDeBusygroup_propaga() {
        when(streamOperations.createGroup(any(), any(), any()))
                .thenThrow(new RuntimeException("connection refused"));

        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                subscriber().subscribe("stream:x", "group-1", payload -> { })
        ).isInstanceOf(RuntimeException.class).hasMessageContaining("connection refused");
    }

    @SuppressWarnings("unchecked")
    @Test
    void mensagemRecebida_chamaHandlerEConfirma() {
        List<String> received = new ArrayList<>();
        subscriber().subscribe("stream:x", "group-1", received::add);

        ArgumentCaptor<StreamListener<String, MapRecord<String, String, String>>> captor =
                ArgumentCaptor.forClass(StreamListener.class);
        verify(container).receive(any(Consumer.class), any(StreamOffset.class), captor.capture());

        MapRecord<String, String, String> record = MapRecord.create("stream:x", Map.of("payload", "hello"));
        captor.getValue().onMessage(record);

        assertThat(received).containsExactly("hello");
        verify(streamOperations).acknowledge("stream:x", "group-1", record.getId());
    }

    @SuppressWarnings("unchecked")
    @Test
    void handlerLancaExcecao_naoConfirmaAMensagem() {
        subscriber().subscribe("stream:x", "group-1", payload -> {
            throw new RuntimeException("falha no processamento");
        });

        ArgumentCaptor<StreamListener<String, MapRecord<String, String, String>>> captor =
                ArgumentCaptor.forClass(StreamListener.class);
        verify(container).receive(any(Consumer.class), any(StreamOffset.class), captor.capture());

        MapRecord<String, String, String> record = MapRecord.create("stream:x", Map.of("payload", "hello"));
        captor.getValue().onMessage(record);

        verify(streamOperations, never())
                .acknowledge(any(), any(), any(org.springframework.data.redis.connection.stream.RecordId.class));
    }
}
