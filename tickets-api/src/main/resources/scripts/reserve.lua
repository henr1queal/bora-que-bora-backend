-- KEYS[1] = ticketType:{ticketTypeId}:activeBatch
-- ARGV[1] = quantity
-- retorna {"-3"} sem lote ativo, {"-2"} lote inconsistente/expirado, {"-1"} estoque insuficiente,
-- ou {remaining, batchId} em caso de sucesso (decremento atômico, sem overselling)
local batchId = redis.call('GET', KEYS[1])
if not batchId then
    return { '-3' }
end

local availableKey = 'batch:' .. batchId .. ':available'
local available = tonumber(redis.call('GET', availableKey))
if available == nil then
    return { '-2' }
end

if available < tonumber(ARGV[1]) then
    return { '-1' }
end

local remaining = redis.call('DECRBY', availableKey, ARGV[1])
return { tostring(remaining), batchId }
