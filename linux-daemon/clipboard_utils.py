import subprocess, os, logging

logger = logging.getLogger("clipto")

def is_wayland() -> bool:
    return os.environ.get("WAYLAND_DISPLAY") is not None

def read_clipboard() -> str:
    try:
        cmd = "wl-paste" if is_wayland() else "xclip -selection clipboard -o"
        result = subprocess.run(cmd.split(), stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True, check=True)
        return result.stdout
    except Exception:
        return ""

def write_clipboard(content: str):
    try:
        cmd = "wl-copy" if is_wayland() else "xclip -selection clipboard"
        subprocess.run(cmd.split(), input=content, text=True, check=True)
    except Exception as e:
        logger.error(f"Clipboard write error: {e}")
