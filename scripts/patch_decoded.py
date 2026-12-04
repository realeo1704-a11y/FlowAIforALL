#!/usr/bin/env python3
"""Patches the decoded Flow APK: adds the native AI activity + launcher shortcut."""
import os
import shutil
import sys

AI_ACTIVITY = (
    '        <activity android:configChanges="orientation|screenSize|keyboardHidden|uiMode" '
    'android:exported="false" android:label="Aggiungi la tua AI" '
    'android:name="com.flowai.hub.AiSettingsActivity" '
    'android:theme="@android:style/Theme.Material.NoActionBar" '
    'android:windowSoftInputMode="adjustResize"/>'
)
SHORTCUT_META = '        <meta-data android:name="android.app.shortcuts" android:resource="@xml/flowai_shortcuts"/>'
MAIN_ALIAS = '        <activity-alias android:exported="true" android:name="com.google.android.apps.labs.whisk.MainActivity" android:targetActivity="com.flowai.hub.FlowMainActivity"/>'


def patch_manifest(decoded):
    path = os.path.join(decoded, 'AndroidManifest.xml')
    with open(path, 'r', encoding='utf-8') as handle:
        manifest = handle.read()

    original_name = 'android:name="com.google.android.apps.labs.whisk.MainActivity"'
    patched_name = 'android:name="com.flowai.hub.FlowMainActivity"'
    if patched_name not in manifest:
        if original_name in manifest:
            # First occurrence is the launcher <activity>; the alias is added below.
            manifest = manifest.replace(original_name, patched_name, 1)
        else:
            raise SystemExit('MainActivity entry not found in AndroidManifest.xml')

    # Repair an alias that a previous run may have renamed by mistake.
    manifest = manifest.replace(
        '<activity-alias android:exported="true" android:name="com.flowai.hub.FlowMainActivity" android:targetActivity="com.flowai.hub.FlowMainActivity"/>',
        '<activity-alias android:exported="true" android:name="com.google.android.apps.labs.whisk.MainActivity" android:targetActivity="com.flowai.hub.FlowMainActivity"/>')

    manifest = manifest.replace('android:label="@string/app_name"', 'android:label="@string/flowai_app_name"', 1)

    if 'com.flowai.hub.AiSettingsActivity' not in manifest:
        manifest = manifest.replace('    </application>', MAIN_ALIAS + '\n' + AI_ACTIVITY + '\n' + SHORTCUT_META + '\n    </application>')

    with open(path, 'w', encoding='utf-8') as handle:
        handle.write(manifest)
    print('manifest patched')


def copy_resources(project, decoded):
    source = os.path.join(project, 'app', 'src', 'main', 'res')
    target = os.path.join(decoded, 'res')
    for folder in ('xml', 'drawable', 'values'):
        os.makedirs(os.path.join(target, folder), exist_ok=True)
        for name in os.listdir(os.path.join(source, folder)):
            if name.startswith('flowai_') or name.startswith('shortcuts_'):
                shutil.copy2(os.path.join(source, folder, name), os.path.join(target, folder, name))
                print('resource ->', folder + '/' + name)


def main():
    if len(sys.argv) != 2:
        raise SystemExit('usage: patch_decoded.py <decoded-dir>')
    decoded = sys.argv[1]
    project = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    patch_manifest(decoded)
    copy_resources(project, decoded)


if __name__ == '__main__':
    main()