package dev.vibe.extension.browser;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.LongConsumer;

/**
 * Unpacks the 7z archive inside Firefox's Windows installer, so that nothing gets installed into the system.
 * It knows the two methods Mozilla uses there: LZMA, and BCJ2 for programs.
 */
final class SevenZip {
    private static final byte[] SIGNATURE = {'7', 'z', (byte)0xbc, (byte)0xaf, 0x27, 0x1c};
    private static final int LZMA = 0x030101, BCJ2 = 0x0303011b;

    private record Coder(int method, byte[] properties, int inputs, int outputs) { }
    private static final class Folder {
        final List<Coder> coders = new ArrayList<>();
        /** Input index to output index. */
        final List<int[]> bonds = new ArrayList<>();
        int[] packed;
        long[] sizes;
        int firstPack;

        int main() {
            for (int i = 0; i < sizes.length; i++) {
                int output = i;
                if (bonds.stream().noneMatch(bond -> bond[1] == output)) return i;
            }
            return 0;
        }
    }
    private static final class Streams {
        long start;
        long[] packSizes = {};
        List<Folder> folders = List.of();
        /** The files in each folder. */
        List<long[]> files = List.of();
    }

    private final RandomAccessFile file;
    private final long base;

    private SevenZip(RandomAccessFile file, long base) {
        this.file = file;
        this.base = base;
    }

    /** Unpacks everything below {@code prefix}. The prefix itself is left out of the new paths. */
    static void unpack(Path installer, Path target, String prefix, LongConsumer progress) throws IOException {
        try (var file = new RandomAccessFile(installer.toFile(), "r")) {
            new SevenZip(file, start(file)).run(target.toAbsolutePath().normalize(), prefix, progress);
        }
    }

    private static long start(RandomAccessFile file) throws IOException {
        // The program in front of the archive is far smaller than this.
        byte[] head = new byte[(int)Math.min(file.length(), 4 << 20)];
        file.seek(0);
        file.readFully(head);
        search: for (int i = 0; i + 32 < head.length; i++) {
            for (int j = 0; j < SIGNATURE.length; j++) if (head[i + j] != SIGNATURE[j]) continue search;
            return i;
        }
        throw new IOException("The installer holds no archive");
    }

    private void run(Path target, String prefix, LongConsumer progress) throws IOException {
        var head = ByteBuffer.wrap(read(base, 32)).order(ByteOrder.LITTLE_ENDIAN);
        var header = ByteBuffer.wrap(read(base + 32 + head.getLong(12), Math.toIntExact(head.getLong(20)))).order(ByteOrder.LITTLE_ENDIAN);
        int type = header.get();
        while (type == 0x17) {
            var packed = streams(header);
            var folder = packed.folders.getFirst();
            byte[] plain = new byte[Math.toIntExact(folder.sizes[folder.main()])];
            try (var input = open(packed, folder)) { full(input, plain); }
            header = ByteBuffer.wrap(plain).order(ByteOrder.LITTLE_ENDIAN);
            type = header.get();
        }
        if (type != 1) throw new IOException("Unknown archive header");
        Streams streams = new Streams();
        type = header.get();
        if (type == 4) {
            streams = streams(header);
            type = header.get();
        }
        if (type != 5) throw new IOException("The archive lists no files");
        int count = number(header);
        String[] names = new String[count];
        boolean[] empty = new boolean[count], blank = new boolean[count];
        for (int property; (property = number(header)) != 0; ) {
            int next = number(header);
            next += header.position();
            switch (property) {
                case 0x0e -> empty = bits(header, count);
                case 0x0f -> {
                    int holes = 0;
                    for (boolean value : empty) if (value) holes++;
                    boolean[] files = bits(header, holes);
                    for (int i = 0, j = 0; i < count; i++) if (empty[i]) blank[i] = files[j++];
                }
                case 0x11 -> {
                    if (header.get() != 0) throw new IOException("Unsupported archive names");
                    for (int i = 0; i < count; i++) {
                        var name = new StringBuilder();
                        for (char letter; (letter = header.getChar()) != 0; ) name.append(letter);
                        names[i] = name.toString().replace('\\', '/');
                    }
                }
                default -> { }
            }
            header.position(next);
        }

        int entry = 0;
        for (int i = 0; i < streams.folders.size(); i++) {
            long[] sizes = streams.files.get(i);
            if (sizes.length == 0) continue;
            try (var input = open(streams, streams.folders.get(i))) {
                for (long size : sizes) {
                    while (empty[entry]) create(target, prefix, names[entry], blank[entry++]);
                    save(input, size, path(target, prefix, names[entry++]), progress);
                }
            }
        }
        for (; entry < count; entry++) if (empty[entry]) create(target, prefix, names[entry], blank[entry]);
    }

    private static Path path(Path target, String prefix, String name) throws IOException {
        if (name == null || !name.startsWith(prefix)) return null;
        Path result = target.resolve(name.substring(prefix.length())).normalize();
        if (!result.startsWith(target)) throw new IOException("The archive leaves its folder: " + name);
        return result;
    }

    private static void create(Path target, String prefix, String name, boolean file) throws IOException {
        Path path = path(target, prefix, name);
        if (path == null) return;
        if (!file) Files.createDirectories(path);
        else {
            Files.createDirectories(path.getParent());
            Files.write(path, new byte[0]);
        }
    }

    private static void save(InputStream input, long size, Path path, LongConsumer progress) throws IOException {
        byte[] buffer = new byte[1 << 16];
        if (path != null) Files.createDirectories(path.getParent());
        try (var output = path == null ? java.io.OutputStream.nullOutputStream() : Files.newOutputStream(path)) {
            while (size > 0) {
                int length = input.read(buffer, 0, (int)Math.min(buffer.length, size));
                if (length <= 0) throw new EOFException("The archive ends too early");
                output.write(buffer, 0, length);
                size -= length;
                progress.accept(length);
            }
        }
    }

    private Streams streams(ByteBuffer in) throws IOException {
        var result = new Streams();
        for (int type; (type = in.get()) != 0; ) {
            switch (type) {
                case 6 -> {
                    result.start = base + 32 + longNumber(in);
                    result.packSizes = new long[number(in)];
                    for (int part; (part = in.get()) != 0; ) {
                        if (part == 9) for (int i = 0; i < result.packSizes.length; i++) result.packSizes[i] = longNumber(in);
                        else if (part == 0x0a) digests(in, result.packSizes.length);
                        else throw new IOException("Unknown archive part " + part);
                    }
                }
                case 7 -> result.folders = folders(in);
                case 8 -> result.files = files(in, result.folders);
                default -> throw new IOException("Unknown archive part " + type);
            }
        }
        if (result.files.isEmpty())
            result.files = result.folders.stream().map(folder -> new long[] {folder.sizes[folder.main()]}).toList();
        return result;
    }

    private static List<Folder> folders(ByteBuffer in) throws IOException {
        if (in.get() != 0x0b) throw new IOException("The archive has no folders");
        int count = number(in), pack = 0;
        if (in.get() != 0) throw new IOException("Unsupported archive folders");
        var result = new ArrayList<Folder>();
        for (int i = 0; i < count; i++) {
            var folder = new Folder();
            int coders = number(in), inputs = 0, outputs = 0;
            for (int j = 0; j < coders; j++) {
                int flags = in.get(), method = 0;
                for (int k = 0; k < (flags & 15); k++) method = method << 8 | in.get() & 255;
                int from = 1, to = 1;
                if ((flags & 16) != 0) {
                    from = number(in);
                    to = number(in);
                }
                byte[] properties = new byte[(flags & 32) != 0 ? number(in) : 0];
                in.get(properties);
                folder.coders.add(new Coder(method, properties, from, to));
                inputs += from;
                outputs += to;
            }
            for (int j = 0; j < outputs - 1; j++) folder.bonds.add(new int[] {number(in), number(in)});
            folder.packed = new int[inputs - (outputs - 1)];
            if (folder.packed.length == 1) {
                for (int j = 0; j < inputs; j++) {
                    int input = j;
                    if (folder.bonds.stream().noneMatch(bond -> bond[0] == input)) folder.packed[0] = j;
                }
            } else for (int j = 0; j < folder.packed.length; j++) folder.packed[j] = number(in);
            folder.sizes = new long[outputs];
            folder.firstPack = pack;
            pack += folder.packed.length;
            result.add(folder);
        }
        for (int type; (type = in.get()) != 0; ) {
            if (type == 0x0c) for (var folder : result) for (int i = 0; i < folder.sizes.length; i++) folder.sizes[i] = longNumber(in);
            else if (type == 0x0a) digests(in, result.size());
            else throw new IOException("Unknown archive part " + type);
        }
        return result;
    }

    private static List<long[]> files(ByteBuffer in, List<Folder> folders) throws IOException {
        int[] counts = new int[folders.size()];
        Arrays.fill(counts, 1);
        int type = in.get();
        if (type == 0x0d) {
            for (int i = 0; i < counts.length; i++) counts[i] = number(in);
            type = in.get();
        }
        var result = new ArrayList<long[]>();
        for (int i = 0; i < counts.length; i++) {
            long[] sizes = new long[counts[i]];
            var folder = folders.get(i);
            long rest = folder.sizes[folder.main()];
            for (int j = 0; j < sizes.length - 1; j++) rest -= sizes[j] = type == 9 ? longNumber(in) : 0;
            if (sizes.length > 0) sizes[sizes.length - 1] = rest;
            result.add(sizes);
        }
        if (type == 9) type = in.get();
        while (type != 0) {
            // The whole download was checked with SHA-256 before.
            if (type != 0x0a) throw new IOException("Unknown archive part " + type);
            digests(in, Arrays.stream(counts).sum());
            type = in.get();
        }
        return result;
    }

    private static void digests(ByteBuffer in, int count) {
        boolean[] present = new boolean[count];
        Arrays.fill(present, true);
        if (in.get() == 0) present = bits(in, count);
        for (boolean value : present) if (value) in.getInt();
    }

    private static boolean[] bits(ByteBuffer in, int count) {
        boolean[] result = new boolean[count];
        for (int i = 0, data = 0; i < count; i++) {
            if (i % 8 == 0) data = in.get();
            result[i] = (data >> 7 - i % 8 & 1) != 0;
        }
        return result;
    }

    private static int number(ByteBuffer in) throws IOException {
        long value = longNumber(in);
        if (value < 0 || value > Integer.MAX_VALUE) throw new IOException("Invalid number in the archive");
        return (int)value;
    }

    private static long longNumber(ByteBuffer in) {
        int first = in.get() & 255;
        long value = 0;
        for (int i = 0, mask = 128; i < 8; i++, mask >>= 1) {
            if ((first & mask) == 0) return value | (long)(first & mask - 1) << 8 * i;
            value |= (in.get() & 255L) << 8 * i;
        }
        return value;
    }

    private byte[] read(long at, int length) throws IOException {
        byte[] data = new byte[length];
        file.seek(at);
        file.readFully(data);
        return data;
    }

    private static void full(InputStream input, byte[] data) throws IOException {
        if (input.readNBytes(data, 0, data.length) != data.length) throw new EOFException("The archive ends too early");
    }

    private InputStream open(Streams streams, Folder folder) throws IOException { return output(streams, folder, folder.main()); }

    private InputStream output(Streams streams, Folder folder, int output) throws IOException {
        int input = 0, at = 0;
        for (var coder : folder.coders) {
            if (output < at + coder.outputs) {
                var inputs = new InputStream[coder.inputs];
                for (int i = 0; i < inputs.length; i++) inputs[i] = input(streams, folder, input + i);
                return switch (coder.method) {
                    case 0 -> inputs[0];
                    case LZMA -> new Lzma(inputs[0], coder.properties, folder.sizes[output]);
                    case BCJ2 -> new Bcj2(inputs, folder.sizes[output]);
                    default -> throw new IOException("Unsupported archive method " + Integer.toHexString(coder.method));
                };
            }
            input += coder.inputs;
            at += coder.outputs;
        }
        throw new IOException("Broken archive folder");
    }

    private InputStream input(Streams streams, Folder folder, int input) throws IOException {
        for (int[] bond : folder.bonds) if (bond[0] == input) return output(streams, folder, bond[1]);
        for (int i = 0; i < folder.packed.length; i++) {
            if (folder.packed[i] != input) continue;
            long at = streams.start;
            for (int j = 0; j < folder.firstPack + i; j++) at += streams.packSizes[j];
            long size = streams.packSizes[folder.firstPack + i];
            // A small part, such as the header, does not need a stream on the file.
            return size < 1 << 16 ? new ByteArrayInputStream(read(at, (int)size)) : new BufferedInputStream(new Slice(at, size), 1 << 16);
        }
        throw new IOException("Broken archive folder");
    }

    /** One part of the file. Several of them are read in turns. */
    private final class Slice extends InputStream {
        private long at, left;
        Slice(long at, long left) {
            this.at = at;
            this.left = left;
        }
        @Override public int read() throws IOException {
            byte[] one = new byte[1];
            return read(one, 0, 1) < 0 ? -1 : one[0] & 255;
        }
        @Override public int read(byte[] data, int offset, int length) throws IOException {
            if (left <= 0) return -1;
            file.seek(at);
            int count = file.read(data, offset, (int)Math.min(length, left));
            if (count > 0) {
                at += count;
                left -= count;
            }
            return count;
        }
    }

    /** Fills a buffer piece by piece. */
    private abstract static class Decoder extends InputStream {
        final byte[] ready;
        int from, to;
        long left;
        Decoder(int buffer, long size) {
            ready = new byte[buffer];
            left = size;
        }
        /** Puts at least one byte into {@link #ready} from {@link #to} on. Only called while bytes are left. */
        abstract void fill() throws IOException;
        @Override public int read() throws IOException {
            if (from == to && !more()) return -1;
            return ready[from++] & 255;
        }
        @Override public int read(byte[] data, int offset, int length) throws IOException {
            if (length == 0) return 0;
            if (from == to && !more()) return -1;
            int count = Math.min(length, to - from);
            System.arraycopy(ready, from, data, offset, count);
            from += count;
            return count;
        }
        private boolean more() throws IOException {
            if (left <= 0) return false;
            fill();
            return true;
        }
    }

    private static final class Range {
        private final InputStream input;
        int range = -1, code;
        Range(InputStream input, boolean lzma) throws IOException {
            this.input = input;
            if (lzma && input.read() != 0) throw new IOException("Broken archive data");
            for (int i = 0; i < (lzma ? 4 : 5); i++) code = code << 8 | next();
        }
        int next() throws IOException {
            int value = input.read();
            if (value < 0) throw new EOFException("The archive ends too early");
            return value;
        }
        int bit(short[] probabilities, int index) throws IOException {
            int probability = probabilities[index], bound = (range >>> 11) * probability, bit;
            if (Integer.compareUnsigned(code, bound) < 0) {
                range = bound;
                probabilities[index] = (short)(probability + (2048 - probability >> 5));
                bit = 0;
            } else {
                range -= bound;
                code -= bound;
                probabilities[index] = (short)(probability - (probability >> 5));
                bit = 1;
            }
            if ((range & 0xff000000) == 0) {
                range <<= 8;
                code = code << 8 | next();
            }
            return bit;
        }
        int direct(int count) throws IOException {
            int result = 0;
            while (count-- > 0) {
                range >>>= 1;
                int below = code - range >>> 31;
                code -= range & below - 1;
                result = result << 1 | 1 - below;
                if ((range & 0xff000000) == 0) {
                    range <<= 8;
                    code = code << 8 | next();
                }
            }
            return result;
        }
        int tree(short[] probabilities, int offset, int bits) throws IOException {
            int node = 1;
            for (int i = 0; i < bits; i++) node = node << 1 | bit(probabilities, offset + node);
            return node - (1 << bits);
        }
        int reverse(short[] probabilities, int offset, int bits) throws IOException {
            int node = 1, result = 0;
            for (int i = 0; i < bits; i++) {
                int bit = bit(probabilities, offset + node);
                node = node << 1 | bit;
                result |= bit << i;
            }
            return result;
        }
    }

    private static short[] probabilities(int size) {
        short[] result = new short[size];
        Arrays.fill(result, (short)1024);
        return result;
    }

    private static final class Lzma extends Decoder {
        /** Bytes that may be decoded past the window before it moves. */
        private static final int STEP = 1 << 20;
        private final Range range;
        private final int window, lc, lpMask, pbMask;
        private final short[] literals, match = probabilities(192), rep = probabilities(12), rep0 = probabilities(12), rep1 = probabilities(12),
                rep2 = probabilities(12), long0 = probabilities(192), slots = probabilities(256), special = probabilities(128), align = probabilities(16);
        private final short[] lengths = probabilities(2 + 16 * 8 * 2 + 256), repeats = probabilities(2 + 16 * 8 * 2 + 256);
        private int state, d0, d1, d2, d3;
        private long done;

        Lzma(InputStream input, byte[] properties, long size) throws IOException {
            super(window(properties, size) + STEP + 273, size);
            window = window(properties, size);
            int packed = properties[0] & 255;
            lc = packed % 9;
            lpMask = (1 << packed / 9 % 5) - 1;
            pbMask = (1 << packed / 45) - 1;
            literals = probabilities(0x300 << lc + packed / 9 % 5);
            range = new Range(input, true);
        }

        private static int window(byte[] properties, long size) throws IOException {
            if (properties.length != 5) throw new IOException("Broken archive settings");
            long window = ByteBuffer.wrap(properties).order(ByteOrder.LITTLE_ENDIAN).getInt(1) & 0xffffffffL;
            window = Math.min(Math.max(window, 4096), Math.max(size, 4096));
            if (window > 256 << 20) throw new IOException("The archive needs too much memory");
            return (int)window;
        }

        @Override void fill() throws IOException {
            if (to + 273 >= ready.length) {
                System.arraycopy(ready, to - window, ready, 0, window);
                from = to = window;
            }
            int at = to, end = (int)Math.min(ready.length - 273, at + left);
            byte[] data = ready;
            while (at < end) {
                int position = (int)done & pbMask;
                if (range.bit(match, state * 16 + position) == 0) {
                    int before = at == 0 ? 0 : data[at - 1] & 255, node = 1;
                    int offset = 0x300 * ((((int)done & lpMask) << lc) + (before >> 8 - lc));
                    if (state >= 7) {
                        int other = data[at - d0 - 1] & 255;
                        while (node < 0x100) {
                            int expected = other >> 7 & 1;
                            other <<= 1;
                            int bit = range.bit(literals, offset + (1 + expected << 8) + node);
                            node = node << 1 | bit;
                            if (bit != expected) break;
                        }
                    }
                    while (node < 0x100) node = node << 1 | range.bit(literals, offset + node);
                    data[at++] = (byte)node;
                    done++;
                    state = state < 4 ? 0 : state < 10 ? state - 3 : state - 6;
                    continue;
                }
                int length;
                if (range.bit(rep, state) == 0) {
                    d3 = d2;
                    d2 = d1;
                    d1 = d0;
                    length = length(lengths, position);
                    state = state < 7 ? 7 : 10;
                    d0 = distance(length);
                    if (d0 == -1) throw new IOException("The archive ends too early");
                } else {
                    if (range.bit(rep0, state) == 0) {
                        if (range.bit(long0, state * 16 + position) == 0) {
                            data[at] = data[at - d0 - 1];
                            at++;
                            done++;
                            state = state < 7 ? 9 : 11;
                            continue;
                        }
                    } else {
                        int distance;
                        if (range.bit(rep1, state) == 0) distance = d1;
                        else {
                            if (range.bit(rep2, state) == 0) distance = d2;
                            else {
                                distance = d3;
                                d3 = d2;
                            }
                            d2 = d1;
                        }
                        d1 = d0;
                        d0 = distance;
                    }
                    length = length(repeats, position);
                    state = state < 7 ? 8 : 11;
                }
                length += 2;
                if (d0 < 0 || d0 >= at || d0 >= done) throw new IOException("Broken archive data");
                for (int source = at - d0 - 1, i = 0; i < length; i++) data[at++] = data[source++];
                done += length;
            }
            // The last match may be longer than what this stream should hold.
            int count = (int)Math.min(at - to, left);
            left -= count;
            to += count;
            if (left > 0) to = at;
        }

        private int length(short[] table, int position) throws IOException {
            if (range.bit(table, 0) == 0) return range.tree(table, 2 + position * 8, 3);
            if (range.bit(table, 1) == 0) return 8 + range.tree(table, 2 + 128 + position * 8, 3);
            return 16 + range.tree(table, 2 + 256, 8);
        }

        private int distance(int length) throws IOException {
            int slot = range.tree(slots, Math.min(length, 3) * 64, 6);
            if (slot < 4) return slot;
            int bits = (slot >> 1) - 1, distance = (2 | slot & 1) << bits;
            if (slot < 14) return distance + range.reverse(special, distance - slot, bits);
            return distance + (range.direct(bits - 4) << 4) + range.reverse(align, 0, 4);
        }
    }

    /** Turns the absolute targets of x86 jumps back into relative ones. */
    private static final class Bcj2 extends Decoder {
        private final InputStream main, calls, jumps;
        private final Range range;
        private final short[] probabilities = probabilities(258);
        private int before, position;

        Bcj2(InputStream[] inputs, long size) throws IOException {
            super(1 << 16, size);
            main = inputs[0] instanceof Lzma ? inputs[0] : new BufferedInputStream(inputs[0]);
            calls = inputs[1];
            jumps = inputs[2];
            range = new Range(inputs[3], false);
        }

        @Override void fill() throws IOException {
            from = to = 0;
            while (left > 0 && to < ready.length - 5) {
                int value = main.read();
                if (value < 0) throw new EOFException("The archive ends too early");
                put(value);
                boolean jump = (value & 0xfe) == 0xe8 || before == 0x0f && (value & 0xf0) == 0x80;
                if (!jump || left == 0) {
                    before = value;
                    continue;
                }
                int index = value == 0xe8 ? before : value == 0xe9 ? 256 : 257;
                if (range.bit(probabilities, index) == 0) {
                    before = value;
                    continue;
                }
                var source = value == 0xe8 ? calls : jumps;
                int target = 0;
                for (int i = 0; i < 4; i++) {
                    int part = source.read();
                    if (part < 0) throw new EOFException("The archive ends too early");
                    target = target << 8 | part;
                }
                target -= position + 4;
                for (int i = 0; i < 4 && left > 0; i++) put(target >>> 8 * i & 255);
                before = target >>> 24;
            }
        }

        private void put(int value) {
            ready[to++] = (byte)value;
            position++;
            left--;
        }
    }
}
