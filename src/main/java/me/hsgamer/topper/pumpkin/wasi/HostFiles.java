package me.hsgamer.topper.pumpkin.wasi;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import wit.imports.pumpkin.plugin.Logging;
import wit.imports.wasi.filesystem.Preopens;
import wit.imports.wasi.filesystem.Types;
import wit.worlds.Plugin;

/**
 * File I/O inside the host's WASI "data" preopen.
 * TeaVM's {@code java.io.File} is in-memory only, so plugins must use
 * {@code wasi:filesystem@0.3.0} to touch real host files.
 */
public final class HostFiles {
    private HostFiles() {
    }

    public static String readText(String fileName) {
        byte[] bytes = read(fileName);
        return bytes == null ? null : new String(bytes, StandardCharsets.UTF_8);
    }

    public static boolean writeText(String fileName, String text) {
        return write(fileName, text.getBytes(StandardCharsets.UTF_8));
    }

    public static byte[] read(String fileName) {
        Types.Descriptor base = dataDirectory();
        if (base == null) {
            return null;
        }
        try (Types.Descriptor dir = base) {
            Types.PathFlags pathFlags = new Types.PathFlags((byte) 0);
            Types.OpenFlags openFlags = new Types.OpenFlags((byte) 0);
            Types.DescriptorFlags descFlags = new Types.DescriptorFlags(
                (byte) Types.DescriptorFlags.READ.value
            );
            Plugin.Result<Types.Descriptor, Types.ErrorCode> open =
                dir.openAt(pathFlags, fileName, openFlags, descFlags);
            if (open.tag != Plugin.Result.OK) {
                Types.ErrorCode error = open.getErr();
                if (!(error instanceof Types.ErrorCode.NoEntry)) {
                    Logging.log(Logging.Level.WARN, "Failed to open " + fileName + ": " + error);
                }
                return null;
            }
            try (Types.Descriptor file = open.getOk()) {
                Plugin.Tuple2<Plugin.StreamReader<Byte>, Plugin.FutureReader<Plugin.Result<Plugin.Tuple0, Types.ErrorCode>>> streams =
                    file.readViaStream(0L);
                Plugin.StreamReader<Byte> reader = streams.f0;
                Plugin.FutureReader<Plugin.Result<Plugin.Tuple0, Types.ErrorCode>> future = streams.f1;
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                try {
                    while (true) {
                        Optional<List<Byte>> chunk = reader.read(8192);
                        if (!chunk.isPresent()) {
                            break;
                        }
                        for (Byte b : chunk.get()) {
                            out.write(b);
                        }
                    }
                } finally {
                    reader.close();
                }
                Optional<Plugin.Result<Plugin.Tuple0, Types.ErrorCode>> done = future.read();
                if (!done.isPresent() || done.get().tag != Plugin.Result.OK) {
                    Logging.log(Logging.Level.WARN, "Failed to read " + fileName + ": "
                        + (done.isPresent() ? done.get().getErr() : "no result"));
                    return null;
                }
                return out.toByteArray();
            }
        } catch (Throwable t) {
            Logging.log(Logging.Level.WARN, "Failed to read " + fileName + ": " + t);
            return null;
        }
    }

    public static boolean write(String fileName, byte[] data) {
        Types.Descriptor base = dataDirectory();
        if (base == null) {
            return false;
        }
        try (Types.Descriptor dir = base) {
            if (!ensureParentDirectories(dir, fileName)) {
                return false;
            }
            Types.PathFlags pathFlags = new Types.PathFlags((byte) 0);
            Types.OpenFlags openFlags = new Types.OpenFlags(
                (byte) (Types.OpenFlags.CREATE.value | Types.OpenFlags.TRUNCATE.value)
            );
            Types.DescriptorFlags descFlags = new Types.DescriptorFlags(
                (byte) Types.DescriptorFlags.WRITE.value
            );
            Plugin.Result<Types.Descriptor, Types.ErrorCode> open =
                dir.openAt(pathFlags, fileName, openFlags, descFlags);
            if (open.tag != Plugin.Result.OK) {
                Logging.log(Logging.Level.WARN, "Failed to open " + fileName + " for writing: " + open.getErr());
                return false;
            }
            try (Types.Descriptor file = open.getOk()) {
                Plugin.StreamPair<Byte> pair = Plugin.StreamOfByte.INSTANCE.create();
                Plugin.FutureReader<Plugin.Result<Plugin.Tuple0, Types.ErrorCode>> future =
                    file.writeViaStream(pair.reader(), 0L);
                int offset = 0;
                try {
                    while (offset < data.length) {
                        int end = Math.min(offset + 8192, data.length);
                        ArrayList<Byte> chunk = new ArrayList<>(end - offset);
                        for (int i = offset; i < end; i++) {
                            chunk.add(data[i]);
                        }
                        int written = pair.writer().write(chunk);
                        if (written <= 0) {
                            break;
                        }
                        offset += written;
                    }
                } finally {
                    pair.writer().close();
                }
                Optional<Plugin.Result<Plugin.Tuple0, Types.ErrorCode>> done = future.read();
                boolean ok = done.isPresent() && done.get().tag == Plugin.Result.OK;
                if (!ok) {
                    Logging.log(Logging.Level.WARN, "Failed to write " + fileName + ": "
                        + (done.isPresent() ? done.get().getErr() : "no result"));
                }
                return ok;
            }
        } catch (Throwable t) {
            Logging.log(Logging.Level.WARN, "Failed to write " + fileName + ": " + t);
            return false;
        }
    }

    private static boolean ensureParentDirectories(Types.Descriptor dir, String fileName) {
        int lastSlash = fileName.lastIndexOf('/');
        if (lastSlash < 0) {
            return true;
        }
        String current = "";
        for (String part : fileName.substring(0, lastSlash).split("/")) {
            if (part.isEmpty()) {
                continue;
            }
            current = current.isEmpty() ? part : current + "/" + part;
            Plugin.Result<Plugin.Tuple0, Types.ErrorCode> result = dir.createDirectoryAt(current);
            if (result.tag != Plugin.Result.OK && !(result.getErr() instanceof Types.ErrorCode.Exist)) {
                Logging.log(Logging.Level.WARN, "Failed to create directory " + current + ": " + result.getErr());
                return false;
            }
        }
        return true;
    }

    private static Types.Descriptor dataDirectory() {
        List<Plugin.Tuple2<Types.Descriptor, String>> dirs = Preopens.getDirectories();
        Types.Descriptor fallback = null;
        for (Plugin.Tuple2<Types.Descriptor, String> dir : dirs) {
            if ("data".equals(dir.f1)) {
                if (fallback != null) {
                    fallback.close();
                }
                return dir.f0;
            }
            if (fallback == null) {
                fallback = dir.f0;
            } else {
                dir.f0.close();
            }
        }
        if (fallback == null) {
            Logging.log(Logging.Level.WARN, "No WASI preopen available (missing fs.read.data / fs.write.data?)");
        }
        return fallback;
    }
}
