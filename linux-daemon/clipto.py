import asyncio
import hashlib
import logging

import toml
import websockets
from clipboard_utils import read_clipboard, write_clipboard
from crypto_utils import decrypt_message, encrypt_message
from zeroconf import ServiceInfo, Zeroconf

logging.basicConfig(
    level=logging.INFO, format="%(asctime)s - %(name)s - %(levelname)s - %(message)s"
)
logger = logging.getLogger("clipto")


class CliptoDaemon:
    def __init__(self):
        self.config = toml.load("config.toml")
        self.port = self.config["Clipto"]["port"]
        self.secret = self.config["Clipto"]["shared_secret"]
        self.local_clipboard_hash = ""
        self.clients = set()

    def hash(self, text: str) -> str:
        return hashlib.sha256(text.encode("utf-8")).hexdigest()

    async def broadcast(self, message: str):
        if not self.clients:
            return
        encrypted = encrypt_message(message, self.secret)
        for ws in list(self.clients):
            try:
                await ws.send(encrypted)
            except:
                self.clients.discard(ws)

    async def monitor_clipboard(self):
        while True:
            # Run in a thread so it doesn't freeze the websocket event loop!
            text = await asyncio.to_thread(read_clipboard)
            if text:
                h = self.hash(text)
                if h != self.local_clipboard_hash:
                    logger.info("Linux clipboard changed. Pushing to Android...")
                    self.local_clipboard_hash = h
                    await self.broadcast(text)
            await asyncio.sleep(0.5)

    async def handler(self, websocket):
        logger.info("Android device connected!")
        self.clients.add(websocket)
        try:
            async for message in websocket:
                decrypted = decrypt_message(message, self.secret)
                h = self.hash(decrypted)
                if h != self.local_clipboard_hash:
                    logger.info("Received from Android. Writing to Linux clipboard...")
                    # Run in a thread so it doesn't freeze the websocket!
                    await asyncio.to_thread(write_clipboard, decrypted)
                    self.local_clipboard_hash = h

                    def read_clipboard() -> str:
                        try:
                            # Force text/plain so we don't accidentally try to send images/binary
                            cmd = (
                                "wl-paste -t text/plain"
                                if is_wayland()
                                else "xclip -selection clipboard -o -t text/plain"
                            )
                            result = subprocess.run(
                                cmd.split(),
                                stdout=subprocess.PIPE,
                                stderr=subprocess.PIPE,
                                check=True,
                            )
                            # Safely decode, ignoring weird characters
                            return result.stdout.decode("utf-8", errors="ignore")
                        except Exception:
                            return ""  # If it's an image or empty, just return nothing
        finally:
            self.clients.discard(websocket)

    async def main(self):
        # Start the clipboard monitor in the background
        asyncio.create_task(self.monitor_clipboard())
        # Start the WebSocket server
        async with websockets.serve(
            self.handler, "0.0.0.0", self.port, ping_interval=None, ping_timeout=None
        ):
            await asyncio.Future()

    def run(self):
        # 1. Register mDNS synchronously BEFORE starting the async loop
        info = ServiceInfo(
            "_clipto._tcp.local.", "CliptoLinux._clipto._tcp.local.", port=self.port
        )
        self.zc = Zeroconf()
        self.zc.register_service(info)
        logger.info(f"mDNS registered. Listening on port {self.port}")

        # 2. Start the async WebSocket server
        try:
            asyncio.run(self.main())
        except KeyboardInterrupt:
            logger.info("Shutting down...")
        finally:
            self.zc.unregister_all_services()
            self.zc.close()


if __name__ == "__main__":
    daemon = CliptoDaemon()
    daemon.run()
