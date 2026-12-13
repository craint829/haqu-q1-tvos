"""Add android:sharedUserId to Clash for Android's binary AndroidManifest.xml.

Another app can only start com.github.kr328.clash.service.TunService if it runs under the same UID as
Clash, because the service keeps android:permission="android.permission.BIND_VPN_SERVICE" (Clash refuses
to build the tunnel without it) and that permission is signature level. Sharing the UID is done with
android:sharedUserId in both manifests plus the same signing key.

The edit is a rebuild, not a patch: "sharedUserId" is inserted as a new attribute name right after the
strings the resource map covers (so the map grows by exactly one entry), the value is appended, and every
string reference in the file is shifted accordingly.

The new attribute must be the FIRST attribute of <manifest>. On the HQQ1 (Android 9) image the package
parser ignores sharedUserId when it is appended after the existing attributes, even though aapt2 reads it
back correctly; placing it first is what aapt2 itself emits and what the device honours.

usage: add_shared_uid.py <in.apk> <out.apk> <sharedUserId>
"""
import struct
import sys
import zipfile

RES_STRING_POOL = 0x0001
RES_XML = 0x0003
RES_XML_START_NAMESPACE = 0x0100
RES_XML_END_NAMESPACE = 0x0101
RES_XML_START_ELEMENT = 0x0102
RES_XML_END_ELEMENT = 0x0103
RES_XML_RESOURCE_MAP = 0x0180

ANDROID_NS = 'http://schemas.android.com/apk/res/android'
ATTR_SHARED_USER_ID = 0x0101000B
NO_STRING = 0xFFFFFFFF


def read_pool(m, off):
    t, h, size = struct.unpack_from('<HHI', m, off)
    count, style_count, flags, strings_start, styles_start = struct.unpack_from('<IIIII', m, off + 8)
    if flags & 0x100:
        raise SystemExit('UTF-8 string pool: not supported')
    out = []
    for i in range(count):
        o = struct.unpack_from('<I', m, off + h + i * 4)[0]
        p = off + strings_start + o
        ln = struct.unpack_from('<H', m, p)[0]
        if ln & 0x8000:
            ln = ((ln & 0x7fff) << 16) | struct.unpack_from('<H', m, p + 2)[0]
            p += 4
        else:
            p += 2
        out.append(m[p:p + ln * 2].decode('utf-16-le'))
    return out, style_count, styles_start - strings_start


def build_pool(strings, style_count, styles_delta):
    count = len(strings)
    offsets = []
    data = bytearray()
    for s in strings:
        offsets.append(len(data))
        encoded = s.encode('utf-16-le')
        data += struct.pack('<H', len(s)) + encoded + b'\x00\x00'
    while len(data) % 4:
        data += b'\x00'
    strings_start = 28 + 4 * count
    size = strings_start + len(data)
    styles_start = strings_start + styles_delta if style_count else 0
    out = bytearray(struct.pack('<HHIIIIII', RES_STRING_POOL, 28, size, count, style_count, 0,
                                strings_start, styles_start))
    for o in offsets:
        out += struct.pack('<I', o)
    out += data
    return bytes(out)


def main():
    src, dst, shared_uid = sys.argv[1], sys.argv[2], sys.argv[3]
    zin = zipfile.ZipFile(src)
    m = zin.read('AndroidManifest.xml')

    _t, xml_header_size, _size = struct.unpack_from('<HHI', m, 0)
    if _t != RES_XML:
        raise SystemExit('not an XML chunk')

    strings, style_count, styles_delta = read_pool(m, xml_header_size)

    # The resource map tells how many leading strings are attribute names, and its ids are kept in
    # ascending order, so the new attribute name goes where its id belongs rather than at the end.
    map_ids = []
    off = xml_header_size
    while off < len(m):
        t, h, size = struct.unpack_from('<HHI', m, off)
        if size == 0:
            break
        if t == RES_XML_RESOURCE_MAP:
            map_ids = list(struct.unpack_from('<%dI' % ((size - h) // 4), m, off + h))
        off += size
    if not map_ids:
        raise SystemExit('no resource map')

    insert_at = len(map_ids)
    for i, rid in enumerate(map_ids):
        if rid > ATTR_SHARED_USER_ID:
            insert_at = i
            break
    new_map_ids = map_ids[:insert_at] + [ATTR_SHARED_USER_ID] + map_ids[insert_at:]
    new_strings = strings[:insert_at] + ['sharedUserId'] + strings[insert_at:] + [shared_uid]
    value_index = len(new_strings) - 1

    def remap(i):
        if i == NO_STRING:
            return i
        return i if i < insert_at else i + 1

    android_ns = remap(strings.index(ANDROID_NS))
    manifest_index = strings.index('manifest')

    body = bytearray()
    off = xml_header_size
    done_manifest = False
    while off < len(m):
        t, h, size = struct.unpack_from('<HHI', m, off)
        if size == 0:
            break
        chunk = bytearray(m[off:off + size])
        if t == RES_STRING_POOL:
            # Rebuilt separately below, from the new string list.
            off += size
            continue
        if t == RES_XML_RESOURCE_MAP:
            chunk = bytearray(struct.pack('<HHI', RES_XML_RESOURCE_MAP, h, h + 4 * len(new_map_ids)))
            for rid in new_map_ids:
                chunk += struct.pack('<I', rid)
        elif t in (RES_XML_START_NAMESPACE, RES_XML_END_NAMESPACE, RES_XML_END_ELEMENT):
            comment = struct.unpack_from('<I', chunk, 12)[0]
            struct.pack_into('<I', chunk, 12, remap(comment))
            prefix, uri = struct.unpack_from('<II', chunk, 16)
            struct.pack_into('<II', chunk, 16, remap(prefix), remap(uri))
        elif t == RES_XML_START_ELEMENT:
            comment = struct.unpack_from('<I', chunk, 12)[0]
            struct.pack_into('<I', chunk, 12, remap(comment))
            ns, name = struct.unpack_from('<II', chunk, 16)
            struct.pack_into('<II', chunk, 16, remap(ns), remap(name))
            attr_start, attr_size = struct.unpack_from('<HH', chunk, 24)
            attr_count = struct.unpack_from('<H', chunk, 28)[0]
            base = 16 + attr_start
            for i in range(attr_count):
                a = base + i * attr_size
                ans, aname, raw, tvs, res0, dtype, data = struct.unpack_from('<IIIHBBI', chunk, a)
                struct.pack_into('<I', chunk, a, remap(ans))
                struct.pack_into('<I', chunk, a + 4, remap(aname))
                struct.pack_into('<I', chunk, a + 8, remap(raw))
                if dtype == 0x03:
                    struct.pack_into('<I', chunk, a + 16, remap(data))
            if name == manifest_index and not done_manifest:
                end = base + attr_count * attr_size
                if end != size:
                    raise SystemExit('attributes do not end the chunk (%d vs %d)' % (end, size))
                new_attr = struct.pack('<IIIHBBI', android_ns, insert_at, value_index, 8, 0, 0x03,
                                       value_index)
                # First attribute of the element, the way aapt2 writes it.
                chunk = chunk[:base] + new_attr + chunk[base:]
                struct.pack_into('<H', chunk, 28, attr_count + 1)
                struct.pack_into('<I', chunk, 4, len(chunk))
                done_manifest = True
        body += chunk
        off += size

    if not done_manifest:
        raise SystemExit('manifest element not found')

    pool = build_pool(new_strings, style_count, styles_delta)
    out = bytearray(struct.pack('<HHI', RES_XML, xml_header_size,
                                xml_header_size + len(pool) + len(body)))
    out += pool
    out += body

    with zipfile.ZipFile(dst, 'w') as zout:
        for item in zin.infolist():
            data = bytes(out) if item.filename == 'AndroidManifest.xml' else zin.read(item.filename)
            info = zipfile.ZipInfo(item.filename, date_time=item.date_time)
            info.compress_type = item.compress_type
            info.external_attr = item.external_attr
            info.internal_attr = item.internal_attr
            info.create_system = item.create_system
            zout.writestr(info, data)
    print('wrote %s (sharedUserId=%s)' % (dst, shared_uid))


main()
