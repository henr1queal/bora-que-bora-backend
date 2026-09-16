-- Mensagens de erro de gateway (Asaas) podem passar de 255 caracteres — a coluna travava a própria
-- gravação da falha (DataIntegrityViolationException), impedindo o consumer de marcar o teste como
-- FAILED e deixando a mensagem presa em reprocessamento infinito no Redis Stream.
ALTER TABLE wallet_verifications ALTER COLUMN failure_reason TYPE TEXT;
