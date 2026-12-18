package com.warkop.desktop;

import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import com.sun.jna.WString;
import com.sun.jna.ptr.PointerByReference;
import com.sun.jna.win32.StdCallLibrary;
import com.sun.jna.NativeLibrary;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.Optional;

/** Stores session data in the current Windows user's Credential Manager. */
public final class WindowsCredentialStore implements SessionCredentialStore {
    private static final String TARGET = "SistemInformasiWarkopDesktop/AuthSession";
    private static final int CRED_TYPE_GENERIC = 1;
    private static final int CRED_PERSIST_LOCAL_MACHINE = 2;
    private static final Advapi32 API = Native.load("Advapi32", Advapi32.class);

    @Override
    public Optional<StoredSession> read() {
        requireWindows();
        PointerByReference result = new PointerByReference();
        if (!API.CredReadW(new WString(TARGET), CRED_TYPE_GENERIC, 0, result)) {
            return Optional.empty();
        }
        Pointer block = result.getValue();
        try {
            Credential credential = new Credential(block);
            if (credential.credentialBlobSize <= 0 || credential.credentialBlobSize > 4096) {
                return Optional.empty();
            }
            byte[] bytes = credential.credentialBlob.getByteArray(0, credential.credentialBlobSize);
            try {
                return Optional.of(decode(new String(bytes, StandardCharsets.UTF_8)));
            } finally {
                Arrays.fill(bytes, (byte) 0);
            }
        } finally {
            API.CredFree(block);
        }
    }

    @Override
    public void write(StoredSession session) {
        requireWindows();
        byte[] bytes = encode(session).getBytes(StandardCharsets.UTF_8);
        Memory blob = new Memory(bytes.length);
        blob.write(0, bytes, 0, bytes.length);
        Credential credential = new Credential();
        credential.flags = 0;
        credential.type = CRED_TYPE_GENERIC;
        credential.targetName = new WString(TARGET);
        credential.comment = new WString("Desktop authentication session");
        credential.lastWritten = new byte[8];
        credential.credentialBlobSize = bytes.length;
        credential.credentialBlob = blob;
        credential.persist = CRED_PERSIST_LOCAL_MACHINE;
        credential.attributeCount = 0;
        credential.attributes = null;
        credential.targetAlias = null;
        credential.userName = new WString("SistemInformasiWarkopDesktop");
        try {
            credential.write();
            if (!API.CredWriteW(credential, 0)) {
                throw new IllegalStateException("Windows Credential Manager tidak dapat menyimpan sesi.");
            }
        } finally {
            Arrays.fill(bytes, (byte) 0);
            blob.clear();
        }
    }

    @Override
    public void clear() {
        requireWindows();
        API.CredDeleteW(new WString(TARGET), CRED_TYPE_GENERIC, 0);
    }

    private static String encode(StoredSession session) {
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        return String.join(".", "1", enc(encoder, session.refreshToken()),
                enc(encoder, String.valueOf(session.idPegawai())), enc(encoder, session.namaPegawai()),
                enc(encoder, session.peran()));
    }

    private static StoredSession decode(String value) {
        String[] parts = value.split("\\.", -1);
        if (parts.length != 5 || !"1".equals(parts[0])) {
            throw new IllegalStateException("Data sesi pada Windows Credential Manager tidak valid.");
        }
        Base64.Decoder decoder = Base64.getUrlDecoder();
        return new StoredSession(dec(decoder, parts[1]), Integer.valueOf(dec(decoder, parts[2])),
                dec(decoder, parts[3]), dec(decoder, parts[4]));
    }

    private static String enc(Base64.Encoder encoder, String value) {
        return encoder.encodeToString((value == null ? "" : value).getBytes(StandardCharsets.UTF_8));
    }

    private static String dec(Base64.Decoder decoder, String value) {
        return new String(decoder.decode(value), StandardCharsets.UTF_8);
    }

    private static void requireWindows() {
        if (!System.getProperty("os.name", "").toLowerCase().contains("windows")) {
            throw new IllegalStateException("Penyimpanan sesi aman saat ini memerlukan Windows Credential Manager.");
        }
    }

    private interface Advapi32 extends StdCallLibrary {
        boolean CredReadW(WString target, int type, int flags, PointerByReference credential);
        boolean CredWriteW(Credential credential, int flags);
        boolean CredDeleteW(WString target, int type, int flags);
        void CredFree(Pointer buffer);
    }

    @Structure.FieldOrder({"flags", "type", "targetName", "comment", "lastWritten", "credentialBlobSize",
        "credentialBlob", "persist", "attributeCount", "attributes", "targetAlias", "userName"})
    public static class Credential extends Structure {
        public int flags;
        public int type;
        public WString targetName;
        public WString comment;
        public byte[] lastWritten = new byte[8];
        public int credentialBlobSize;
        public Pointer credentialBlob;
        public int persist;
        public int attributeCount;
        public Pointer attributes;
        public WString targetAlias;
        public WString userName;

        public Credential() { }
        public Credential(Pointer pointer) { super(pointer); read(); }
    }
}
