#!/usr/bin/env python3
"""
CI helper to synchronize Firebase configuration and applicationId from GitHub Secrets
without altering the AI Studio workspace defaults in git.
"""

from __future__ import annotations

import json
import os
import re
import sys
from pathlib import Path
from xml.sax.saxutils import escape as xml_escape

ROOT = Path(__file__).resolve().parent.parent
GOOGLE_SERVICES_PATH = ROOT / "app" / "google-services.json"
FIREBASE_CONFIG_XML_PATH = ROOT / "app" / "src" / "main" / "res" / "values" / "firebase_applet_config.xml"
BUILD_GRADLE_PATH = ROOT / "app" / "build.gradle.kts"
AI_STUDIO_DEFAULT_PROJECT_ID = "gen-lang-client-0249035275"
APP_ID_PATTERN = re.compile(r'applicationId\s*=\s*"([^"]+)"')
VALID_APP_ID_PATTERN = re.compile(r"^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+$")


def fail(message: str) -> None:
    print(f"::error::{message}", file=sys.stderr)
    sys.exit(1)


def extract_android_packages(data: dict) -> list[str]:
    packages: list[str] = []
    for client in data.get("client", []) or []:
        if not isinstance(client, dict):
            continue
        pkg = (
            client.get("client_info", {})
            .get("android_client_info", {})
            .get("package_name", "")
        )
        if isinstance(pkg, str) and pkg.strip():
            packages.append(pkg.strip())
    return packages


def main() -> None:
    raw_gs_json = os.environ.get("GOOGLE_SERVICES_JSON", "").strip()
    firestore_db_id = os.environ.get("FIRESTORE_DATABASE_ID", "").strip() or "(default)"
    custom_app_id = os.environ.get("CUSTOM_APPLICATION_ID", "").strip()

    from_secret = bool(raw_gs_json)

    if from_secret:
        try:
            gs_data = json.loads(raw_gs_json)
        except json.JSONDecodeError as exc:
            fail(
                "Secret GOOGLE_SERVICES_JSON is not valid JSON. Make sure you copied the full "
                f"contents of google-services.json from Firebase Android app settings ({exc})."
            )
        if not isinstance(gs_data, dict):
            fail("Secret GOOGLE_SERVICES_JSON must be a JSON object.")

        packages = extract_android_packages(gs_data)
        if not packages:
            fail(
                "GOOGLE_SERVICES_JSON does not contain any Android client package_name. "
                "Add an Android app in Firebase Project Settings and download google-services.json."
            )

        GOOGLE_SERVICES_PATH.write_text(raw_gs_json + "\n", encoding="utf-8")
        project_id = str(gs_data.get("project_info", {}).get("project_id", "")).strip()
        print(f"Loaded app/google-services.json from repository secret (project_id={project_id}, packages={packages}).")

        if project_id != AI_STUDIO_DEFAULT_PROJECT_ID:
            xml_content = (
                '<?xml version="1.0" encoding="utf-8" standalone="no"?>\n'
                "<resources>\n"
                f'    <string name="firestore_database_id" translatable="false">{xml_escape(firestore_db_id)}</string>\n'
                "</resources>\n"
            )
            FIREBASE_CONFIG_XML_PATH.write_text(xml_content, encoding="utf-8")
            print(f"Switched firestore_database_id to '{firestore_db_id}' for Firebase project '{project_id}'.")
    else:
        if not GOOGLE_SERVICES_PATH.is_file():
            fail(
                "Missing app/google-services.json! Add repository secret GOOGLE_SERVICES_JSON "
                "or commit app/google-services.json to your private repo."
            )
        try:
            gs_data = json.loads(GOOGLE_SERVICES_PATH.read_text(encoding="utf-8"))
            packages = extract_android_packages(gs_data if isinstance(gs_data, dict) else {})
        except Exception:
            packages = []

    gradle_text = BUILD_GRADLE_PATH.read_text(encoding="utf-8")
    match = APP_ID_PATTERN.search(gradle_text)
    if not match:
        fail("Could not find applicationId in app/build.gradle.kts.")
    current_app_id = match.group(1)

    target_app_id = current_app_id
    if custom_app_id:
        if not VALID_APP_ID_PATTERN.match(custom_app_id):
            fail(
                f"CUSTOM_APPLICATION_ID '{custom_app_id}' is not a valid Android package name "
                "(example: com.wanyambi.portal)."
            )
        if packages and custom_app_id not in packages:
            fail(
                f"CUSTOM_APPLICATION_ID ('{custom_app_id}') does not match package_name in "
                f"google-services.json ({packages}). Update CUSTOM_APPLICATION_ID to '{packages[0]}' "
                "or leave CUSTOM_APPLICATION_ID blank so CI auto-detects it."
            )
        target_app_id = custom_app_id
    elif from_secret and packages and current_app_id not in packages:
        target_app_id = packages[0]
        print(
            f"CUSTOM_APPLICATION_ID was not set; auto-detected applicationId '{target_app_id}' "
            "from GOOGLE_SERVICES_JSON."
        )

    if target_app_id != current_app_id:
        updated_gradle = APP_ID_PATTERN.sub(
            f'applicationId = "{target_app_id}"',
            gradle_text,
            count=1,
        )
        BUILD_GRADLE_PATH.write_text(updated_gradle, encoding="utf-8")
        print(f"Updated applicationId in app/build.gradle.kts: {current_app_id} -> {target_app_id}")
    else:
        print(f"Using applicationId: {current_app_id}")


if __name__ == "__main__":
    main()
