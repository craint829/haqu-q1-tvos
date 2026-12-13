"""Export com.github.kr328.clash.service.TunService in Clash for Android's binary AndroidManifest.xml.

The service is declared exported="false", which blocks every other app from starting it. Flipping that
one attribute to true is the whole edit, and it only rewrites an existing 32-bit field, so no chunk size
changes and the rest of the manifest is untouched.

android:permission="android.permission.BIND_VPN_SERVICE" is deliberately KEPT. Clash checks for it at
runtime and refuses to build the tunnel without it ("does not require android.permission.BIND_VPN_SERVICE").
Because that permission is signature level, an exported service is still not startable from outside — the
caller has to run under Clash's UID, which is what android:sharedUserId plus the same signing key does
(see add_shared_uid.py and docs/VPN-BACKGROUND.md).

usage: patch_manifest.py <in.apk> <out.apk> [new-permission | -]

  The optional third argument replaces android:permission. Pass "-" (the default) to keep it.
"""
import struct
import sys
import zipfile

TARGET = 'com.github.kr328.clash.service.TunService'
ATTR_EXPORTED = 'exported'
ATTR_PERMISSION = 'permission'
# Empty means "leave android:permission alone", which is what the shipped patch uses.
NEW_PERMISSION = ''

RES_XML_START_ELEMENT = 0x0102


def read_pool(m, off):
    t, h, size = struct.unpack_from('<HHI', m, off)
    if t != 0x0001:
        raise SystemExit('no string pool at %d' % off)
    count, _styles, flags, strings_start, _styles_start = struct.unpack_from('<IIIII', m, off + 8)
    utf8 = bool(flags & 0x100)
    out = []
    for i in range(count):
        o = struct.unpack_from('<I', m, off + h + i * 4)[0]
        p = off + strings_start + o
        if utf8:
            ln = m[p]
            if ln & 0x80:
                ln = ((ln & 0x7f) << 8) | m[p + 1]
                p += 2
            else:
                p += 1
            out.append(m[p:p + ln].decode('utf-8', errors='replace'))
        else:
            ln = struct.unpack_from('<H', m, p)[0]
            if ln & 0x8000:
                ln = ((ln & 0x7fff) << 16) | struct.unpack_from('<H', m, p + 2)[0]
                p += 4
            else:
                p += 2
            out.append(m[p:p + ln * 2].decode('utf-16-le', errors='replace'))
    return out


def patch(manifest):
    m = bytearray(manifest)
    t, hs, _size = struct.unpack_from('<HHI', m, 0)
    if t != 0x0003:
        raise SystemExit('not an XML chunk')
    strings = read_pool(m, hs)
    target = strings.index(TARGET)
    new_perm = strings.index(NEW_PERMISSION) if NEW_PERMISSION else -1
    name_attr = strings.index('name')
    exported_name = strings.index(ATTR_EXPORTED)
    permission_name = strings.index(ATTR_PERMISSION)

    off = hs
    patched = 0
    while off < len(m):
        t, h, size = struct.unpack_from('<HHI', m, off)
        if size == 0:
            break
        if t == RES_XML_START_ELEMENT:
            attr_start, attr_size = struct.unpack_from('<HH', m, off + 24)
            attr_count = struct.unpack_from('<H', m, off + 28)[0]
            base = off + 16 + attr_start
            attrs = []
            for i in range(attr_count):
                a = base + i * attr_size
                _ans, aname, raw, tv_size, _res0, data_type, data = struct.unpack_from('<IIIHBBI', m, a)
                attrs.append((a, aname, raw, data_type, data))
            # The class name lives in the android:name attribute, not in the element name.
            if not any(aname == name_attr and data == target for _a, aname, _r, _t, data in attrs):
                off += size
                continue
            print('service element at %#x' % off)
            for a, aname, raw, data_type, data in attrs:
                if aname == exported_name:
                    print('  exported: %d -> -1' % struct.unpack_from('<i', m, a + 16)[0])
                    struct.pack_into('<i', m, a + 16, -1)
                    patched += 1
                elif aname == permission_name and NEW_PERMISSION:
                    print('  permission: %r(%d) -> %r(%d)'
                          % (strings[data], data, NEW_PERMISSION, new_perm))
                    struct.pack_into('<I', m, a + 8, new_perm)
                    struct.pack_into('<I', m, a + 16, new_perm)
                    patched += 1
        off += size
    if patched < 1:
        raise SystemExit('expected at least the exported edit, made %d' % patched)
    return bytes(m)


def main():
    src, dst = sys.argv[1], sys.argv[2]
    if len(sys.argv) > 3:
        global NEW_PERMISSION
        NEW_PERMISSION = '' if sys.argv[3] == '-' else sys.argv[3]
    zin = zipfile.ZipFile(src)
    manifest = patch(zin.read('AndroidManifest.xml'))
    with zipfile.ZipFile(dst, 'w') as zout:
        for item in zin.infolist():
            data = manifest if item.filename == 'AndroidManifest.xml' else zin.read(item.filename)
            info = zipfile.ZipInfo(item.filename, date_time=item.date_time)
            info.compress_type = item.compress_type
            info.external_attr = item.external_attr
            info.internal_attr = item.internal_attr
            info.create_system = item.create_system
            zout.writestr(info, data)
    print('wrote %s' % dst)


main()
