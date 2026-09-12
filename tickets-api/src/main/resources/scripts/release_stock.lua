-- KEYS[1] = batch:{batchId}:available
-- KEYS[2] = order:{orderId}:stockReleased (marcador de idempotência)
-- ARGV[1] = quantity
-- Devolve a quantidade ao estoque de um pedido que falhou/expirou/foi cancelado DEPOIS do checkout
-- (o hold da reserva já foi apagado nesse ponto, diferente do release_expired_reservation.lua).
-- Idempotente: reentrega do Kafka do mesmo orderId não libera estoque duas vezes.
-- retorna 1 se liberou agora, 0 se já tinha sido liberado antes
if redis.call('EXISTS', KEYS[2]) == 1 then
    return 0
end

redis.call('INCRBY', KEYS[1], ARGV[1])
redis.call('SET', KEYS[2], '1', 'EX', 86400)
return 1
