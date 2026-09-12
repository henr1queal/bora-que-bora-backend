-- Controle manual de quando a validação de ingresso (portaria) é permitida — produtora ou ROOT
-- decidem quando "abrir os portões", independente do horário do evento.
ALTER TABLE events ADD COLUMN gates_open BOOLEAN NOT NULL DEFAULT false;
