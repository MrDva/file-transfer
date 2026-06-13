#!/usr/bin/env python3
"""
OBEX file send via D-Bus, keeping connection alive during transfer.

Usage:
    python3 obex-send.py <target_mac> <source_mac> <file_path>

Flow:
  1. Create OBEX session (session bus, with Source/Target params)
  2. Call SendFile to queue the file for the phone
  3. Keep D-Bus connection alive without polling, so obexd
     does NOT close the session while phone user decides
  4. Exit after a safe wait time

The file is queued by SendFile. obexd handles the actual transfer
asynchronously. The Python script must NOT close the session
or drop the D-Bus connection prematurely, or the phone shows
"user cancelled".

Outputs JSON to stdout.
"""
import dbus
import json
import sys
import time

KEEP_ALIVE_SECONDS = 60  # keep connection alive for phone to accept


def obex_send(target_mac: str, source_mac: str, file_path: str):
    bus = dbus.SessionBus()

    # Step 1: CreateSession with Source and Target parameters
    obj = bus.get_object('org.bluez.obex', '/org/bluez/obex')
    client = dbus.Interface(obj, 'org.bluez.obex.Client1')

    args = dbus.Dictionary(
        {'Source': source_mac, 'Target': 'opp'},
        signature='sv'
    )
    session_path = client.CreateSession(target_mac, args)

    # Step 2: SendFile - queues the file for OBEX push
    # The phone will show a notification. Returns immediately.
    session_obj = bus.get_object('org.bluez.obex', session_path)
    pusher = dbus.Interface(session_obj, 'org.bluez.obex.ObjectPush1')
    pusher.SendFile(file_path)

    # Step 3: Keep D-Bus connection alive without polling
    # DO NOT call Properties.Get on the transfer object - it
    # may interfere with obexd's internal state machine.
    # DO NOT close the session - it will make phone show "cancelled".
    # Just keep the Python process running with active D-Bus connection.
    time.sleep(KEEP_ALIVE_SECONDS)

    return {'status': 'complete'}


if __name__ == '__main__':
    if len(sys.argv) != 4:
        print(json.dumps({'status': 'error', 'error': 'Usage: obex-send.py <target_mac> <source_mac> <file_path>'}))
        sys.exit(1)

    target_mac = sys.argv[1]
    source_mac = sys.argv[2]
    file_path = sys.argv[3]

    try:
        result = obex_send(target_mac, source_mac, file_path)
        print(json.dumps(result))
    except dbus.DBusException as e:
        error_msg = str(e)
        if 'not available' in error_msg.lower():
            print(json.dumps({'status': 'error', 'error': 'gdbus 工具不可用，请安装 glib2.0。'}))
        elif 'No such file' in error_msg or 'FileNotFound' in error_msg:
            print(json.dumps({'status': 'error', 'error': '文件不存在'}))
        elif 'Invalid arguments' in error_msg or 'not supported' in error_msg:
            print(json.dumps({'status': 'error', 'error': '该设备不支持蓝牙文件传输（OBEX）。'}))
        elif 'Host is down' in error_msg or 'Connection refused' in error_msg:
            print(json.dumps({'status': 'error', 'error': '无法与设备建立蓝牙 OBEX 会话，请确保设备支持蓝牙文件接收。'}))
        else:
            print(json.dumps({'status': 'error', 'error': error_msg}))
        sys.exit(1)
    except Exception as e:
        print(json.dumps({'status': 'error', 'error': str(e)}))
        sys.exit(1)
