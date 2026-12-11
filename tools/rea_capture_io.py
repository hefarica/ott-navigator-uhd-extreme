"""File/evidence safeguards; these do not reserve or control an Android device."""
from __future__ import annotations

import copy
import json
import os
import re
import tempfile
from pathlib import Path

UNSET_VALUES = {"", "sin definir", "undefined", "not defined", "not set", "no definido"}
PRIVATE_TITLES = {"usuario", "username", "contraseña", "password"}
AUTH_QUERY = re.compile(r"[?&](?:username|password|token)=", re.IGNORECASE)


def ensure_privacy(tree):
    """Refuse visible provider secrets before any XML/image is persisted."""
    parents = {child: parent for parent in tree.iter() for child in parent}
    for node in tree.iter("node"):
        text, description = node.get("text", ""), node.get("content-desc", "")
        if AUTH_QUERY.search(text) or AUTH_QUERY.search(description):
            raise ValueError("Authenticated URL visible; capture refused")
        if node.get("password") == "true" and (text or description):
            raise ValueError("Nonempty password field visible; capture refused")
        if node.get("resource-id", "").endswith("/field_title") and text.strip().casefold() in PRIVATE_TITLES:
            parent = parents.get(node)
            if parent is not None:
                values = [n.get("text", "") for n in parent.iter("node") if n.get("resource-id", "").endswith("/field_value")]
                if any(value.strip().casefold() not in UNSET_VALUES for value in values):
                    raise ValueError("Private provider field visible; capture refused")


def validate_dump_receipt(device_path, stdout):
    if not re.fullmatch(r"/sdcard/rea-\d+\.xml", device_path):
        raise ValueError("Fresh XML path must be /sdcard/rea-<integer>.xml")
    if "ERROR" in stdout.upper() or not re.search(r"dumped to:\s*" + re.escape(device_path) + r"(?:\s|$)", stdout):
        raise ValueError("UIAutomator did not confirm its exact fresh XML path")


def redacted_command(command):
    """Input text is executed by the caller but is never copied into the manifest."""
    command = list(command)
    for index in range(len(command) - 2):
        if command[index:index + 3] == ["shell", "input", "text"]:
            return command[:index + 3] + ["[TEXT_INPUT_REDACTED]"]
    return command


def write_new(path, payload):
    """Exclusive creation: retries cannot overwrite an earlier evidence file."""
    with Path(path).open("xb") as stream:
        stream.write(payload)
        stream.flush()
        os.fsync(stream.fileno())


def append_manifest_atomic(path, entry, initial):
    """Short file-update lock only; this is NOT an AVD/device exclusivity lock."""
    path = Path(path)
    lock_path = path.with_name(path.name + ".append.lock")
    lock_fd = os.open(str(lock_path), os.O_CREAT | os.O_EXCL | os.O_WRONLY, 0o600)
    temporary = None
    try:
        with os.fdopen(lock_fd, "w", encoding="utf-8") as lock:
            lock.write(json.dumps({"pid": os.getpid(), "scope": "manifest append only; no AVD reservation"}))
        manifest = json.loads(path.read_text(encoding="utf-8")) if path.exists() else copy.deepcopy(initial)
        for field in ("schema_version", "session_id", "apk"):
            if manifest.get(field) != initial.get(field):
                raise ValueError("Manifest belongs to a different schema/session/APK; append refused")
        if any(old["ev_id"] == entry["ev_id"] for old in manifest["captures"]):
            raise ValueError("Duplicate ev_id; manifest unchanged")
        device_path = entry.get("xml_capture", {}).get("device_path")
        if device_path and any(old.get("xml_capture", {}).get("device_path") == device_path for old in manifest["captures"]):
            raise ValueError("Reused device XML path; manifest unchanged")
        manifest["captures"].append(entry)
        fd, name = tempfile.mkstemp(prefix="manifest-", suffix=".tmp", dir=path.parent)
        temporary = Path(name)
        with os.fdopen(fd, "w", encoding="utf-8", newline="\n") as stream:
            json.dump(manifest, stream, ensure_ascii=False, indent=2)
            stream.write("\n")
            stream.flush()
            os.fsync(stream.fileno())
        os.replace(temporary, path)
        temporary = None
    finally:
        if temporary is not None:
            temporary.unlink(missing_ok=True)
        lock_path.unlink(missing_ok=True)
