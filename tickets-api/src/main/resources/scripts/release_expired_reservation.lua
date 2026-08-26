-- KEYS[1] = reservation:{reservationId}
-- devolve a quantidade ao estoque do lote e apaga o hold, só se ele ainda estiver HELD
-- (evita corrida com um checkout que tenha acabado de confirmar e apagado a chave)
local status = redis.call('HGET', KEYS[1], 'status')
if status ~= 'HELD' then
    return 0
end

local batchId = redis.call('HGET', KEYS[1], 'batchId')
local quantity = redis.call('HGET', KEYS[1], 'quantity')
redis.call('INCRBY', 'batch:' .. batchId .. ':available', quantity)
redis.call('DEL', KEYS[1])
return 1
