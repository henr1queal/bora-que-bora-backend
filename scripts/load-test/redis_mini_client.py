"""Cliente Redis mínimo (protocolo RESP puro, sem dependência externa) — só GET/AUTH,
o suficiente pra conferir o contador de estoque depois de um teste de carga."""
import socket


def _encode(*args):
    out = f"*{len(args)}\r\n".encode()
    for a in args:
        b = str(a).encode()
        out += f"${len(b)}\r\n".encode() + b + b"\r\n"
    return out


class MiniRedis:
    def __init__(self, host="localhost", port=6379, password=None):
        self.sock = socket.create_connection((host, port), timeout=5)
        self.buf = b""
        if password:
            self._send("AUTH", password)
            self._read_reply()

    def _send(self, *args):
        self.sock.sendall(_encode(*args))

    def _readline(self):
        while b"\r\n" not in self.buf:
            chunk = self.sock.recv(4096)
            if not chunk:
                break
            self.buf += chunk
        line, self.buf = self.buf.split(b"\r\n", 1)
        return line

    def _read_reply(self):
        line = self._readline()
        prefix, rest = line[:1], line[1:]
        if prefix == b"+":
            return rest.decode()
        if prefix == b"-":
            raise RuntimeError(rest.decode())
        if prefix == b":":
            return int(rest)
        if prefix == b"$":
            n = int(rest)
            if n == -1:
                return None
            while len(self.buf) < n + 2:
                self.buf += self.sock.recv(4096)
            data, self.buf = self.buf[:n], self.buf[n + 2:]
            return data.decode()
        if prefix == b"*":
            n = int(rest)
            if n == -1:
                return None
            return [self._read_reply() for _ in range(n)]
        raise RuntimeError(f"resposta inesperada do Redis: {line!r}")

    def get(self, key):
        self._send("GET", key)
        return self._read_reply()

    def close(self):
        self.sock.close()
