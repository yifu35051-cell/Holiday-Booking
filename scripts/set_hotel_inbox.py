"""Validate the dedicated hotel mailbox over TLS before replacing its IMAP secret."""
import base64
import imaplib
import os
from pathlib import Path
import ssl
import sys
import tempfile

FOLDER = Path(os.environ.get("HOTEL_REPLY_DIR", str(Path.home() / ".config" / "holiday-replies")))
SECRET = FOLDER / "imap.secret"
ACCOUNT = os.environ.get("MAIL_HOTEL_REPLY_TO", "").strip()
IMAP_HOST = os.environ.get("MAIL_IMAP_HOST", "").strip()


def validate(token):
    if not ACCOUNT or not IMAP_HOST:
        raise SystemExit("Set MAIL_HOTEL_REPLY_TO and MAIL_IMAP_HOST environment variables first.")
    phase = "TLS connection"
    try:
        with imaplib.IMAP4_SSL(
            IMAP_HOST, 993, ssl_context=ssl.create_default_context(), timeout=12
        ) as box:
            phase = "login"
            box.login(ACCOUNT, token.decode("utf-8"))
            phase = "read-only INBOX selection"
            result, _ = box.select("INBOX", readonly=True)
            if result != "OK":
                raise ValueError()
    except Exception as error:
        # Server response text may contain account details. Only report a safe category.
        print("IMAP validation failed during", phase, "(" + type(error).__name__ + ").")
        if phase == "login":
            print("Use the client-specific password for the SCU student mailbox. Check IMAP is enabled.")
        if phase.startswith("read-only"):
            print("Login succeeded. Check client access and IMAP restrictions in mailbox settings.")
        raise SystemExit("No new password was saved.") from None


def main():
    raw = sys.stdin.buffer.readline().strip()
    if raw == b"DISABLE":
        SECRET.unlink(missing_ok=True)
        print("Mailbox sync disabled.")
        return
    token = base64.b64decode(raw, validate=True)
    if not token or len(token) > 512 or any(x in token for x in (b"\n", b"\r", b"\0")):
        raise SystemExit("Provide the client-specific password on one line.")
    validate(token)
    # The setgid directory shares only this credential with the booking container.
    with tempfile.NamedTemporaryFile(dir=FOLDER, delete=False) as handle:
        handle.write(token)
        os.fchmod(handle.fileno(), 0o640)
    os.replace(handle.name, SECRET)
    print("IMAP login verified. Hotel reply sync enabled. No restart needed.")


if __name__ == "__main__":
    main()

