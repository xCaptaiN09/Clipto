import base64, hashlib
from cryptography.fernet import Fernet

def get_fernet_key(shared_secret: str) -> bytes:
    return base64.urlsafe_b64encode(hashlib.sha256(shared_secret.encode('utf-8')).digest())

def encrypt_message(message: str, shared_secret: str) -> str:
    return Fernet(get_fernet_key(shared_secret)).encrypt(message.encode('utf-8')).decode('utf-8')

def decrypt_message(encrypted_message: str, shared_secret: str) -> str:
    return Fernet(get_fernet_key(shared_secret)).decrypt(encrypted_message.encode('utf-8')).decode('utf-8')
