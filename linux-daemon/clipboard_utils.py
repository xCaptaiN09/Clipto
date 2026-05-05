import logging
import os
import subprocess

logger = logging.getLogger("clipto")


def is_wayland() -> bool:
    return os.environ.get("WAYLAND_DISPLAY") is not None


def read_clipboard() -> str:
    try:
        cmd = "wl-paste" if is_wayland() else "xclip -selection clipboard -o"
        result = subprocess.run(
            cmd.split(), stdout=subprocess.PIPE, stderr=subprocess.PIPE, check=True
        )
        # Safely decode, ignoring weird characters or images
        return result.stdout.decode("utf-8", errors="ignore")
    except Exception:
        return ""  # If it's an image or empty, just return nothing


def write_clipboard(content: str):
    try:
        cmd = "wl-copy" if is_wayland() else "xclip -selection clipboard"
        subprocess.run(cmd.split(), input=content, text=True, check=True)
    except Exception as e:
        logger.error(f"Clipboard write error: {e}")
