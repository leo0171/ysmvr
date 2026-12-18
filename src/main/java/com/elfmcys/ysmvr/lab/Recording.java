package com.elfmcys.ysmvr.lab;

import static com.elfmcys.ysmvr.lab.Texts.tr;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import static com.elfmcys.ysmvr.lab.Motion.*;

/** Text format with a fixed schema. No world coordinates, user names, or paths from input data. */
public final class Recording {
    private static final String FORMAT = "YSMVRREC 1 " + FPS + " ROOM_Y_UP METRES YXZ_DEG";
    private static final String ORDER = String.join(" ", Arrays.stream(JOINTS).map(Enum::name).toList());
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");
    private static final long MAX_BYTES = 24L << 20;

    private Recording() {}

    public static List<Path> list(Path folder) throws IOException {
        if (!Files.isDirectory(folder)) return List.of();
        try (var paths = Files.list(folder)) {
            return paths.filter(p -> p.getFileName().toString().endsWith(".ysmvrrec")
                            && Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
                    .sorted(Comparator.comparingLong((Path p) -> p.toFile().lastModified()).reversed())
                    .limit(200).toList();
        }
    }

    public static Path save(Path folder, Clip clip) throws IOException {
        Files.createDirectories(folder);
        Path temp = Files.createTempFile(folder, ".motion-", ".part");
        try {
            try (var out = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                out.write(FORMAT + (clip.leftHanded() ? " LEFT" : " RIGHT"));
                out.newLine();
                out.write(ORDER);
                out.newLine();
                out.write(clip.name().replaceAll("[\\p{Cntrl}]", " ").strip());
                out.newLine();
                out.write(Integer.toString(clip.size()));
                out.newLine();
                for (Frame frame : clip.frames()) {
                    out.write(Integer.toString(frame.mask()));
                    for (Point point : frame.points()) {
                        write(out,point.pos(), 16);
                        write(out,point.rotation(), 3600);
                    }
                    out.newLine();
                }
            }
            Path path = folder.resolve(STAMP.format(LocalDateTime.now()) + ".ysmvrrec");
            return Files.move(temp, path);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static void write(Writer writer, V v, double limit) throws IOException {
        for (int i = 0; i < 3; i++) {
            double x = checked(v.at(i), limit);
            writer.write(" " + Double.toString(Math.rint(x * 100000) / 100000));
        }
    }

    private static double checked(double v, double limit) throws IOException {
        if (!Double.isFinite(v) || Math.abs(v) > limit) throw new IOException(tr("ysmvr.file.position_or_rotation_out_of_range"));
        return v;
    }

    private static String line(BufferedReader reader) throws IOException {
        String s = reader.readLine();
        if (s == null || s.length() > 2048) throw new IOException(tr("ysmvr.file.truncated_data_or_long_line"));
        return s;
    }

    public static Clip read(Path path) throws IOException {
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || Files.size(path) > MAX_BYTES)
            throw new IOException(tr("ysmvr.file.file_unavailable_or_too_large"));
        try (var in=new DataInputStream(new BufferedInputStream(Files.newInputStream(path)))) {
            in.mark(4);
            int magic=in.readUnsignedShort();
            if(magic==0x5956) {
                in.reset();
                return ViveTake.decode(in);
            }
        } catch(EOFException e) { throw new IOException(tr("ysmvr.file.incomplete_vr_replay"),e); }
        try (var in = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String header = line(in);
            boolean left = header.equals(FORMAT + " LEFT");
            if (!left && !header.equals(FORMAT + " RIGHT")) throw new IOException(tr("ysmvr.file.incompatible_replay_version_or_coordinates"));
            if (!line(in).equals(ORDER)) throw new IOException(tr("ysmvr.file.wrong_tracker_order"));
            String name = line(in);
            if (name.isBlank() || name.length() > 64 || name.chars().anyMatch(Character::isISOControl))
                throw new IOException(tr("ysmvr.file.invalid_motion_name"));
            int count = Integer.parseInt(line(in));
            if (count < 1 || count > LIMIT) throw new IOException(tr("ysmvr.file.replay_duration_out_of_range"));
            var frames = new ArrayList<Frame>(count);
            for (int i = 0; i < count; i++) {
                String[] fields = line(in).split(" ", -1);
                if (fields.length != 1+6*JOINTS.length) throw new IOException(tr("ysmvr.file.wrong_tracking_column_count"));
                int mask = Integer.parseInt(fields[0]);
                var points = new ArrayList<Point>(JOINTS.length);
                for (int k=1; k<fields.length; k+=6)
                    points.add(new Point(vector(fields,k,16), vector(fields,k+3,3600)));
                frames.add(new Frame(mask, points));
            }
            if (in.readLine() != null) throw new IOException(tr("ysmvr.file.extra_replay_frames"));
            return new Clip(name,left,frames);
        } catch (IllegalArgumentException e) {
            throw new IOException(tr("ysmvr.file.invalid_replay_data"),e);
        }
    }

    private static V vector(String[] f, int i, double limit) throws IOException {
        return new V(checked(Double.parseDouble(f[i]),limit), checked(Double.parseDouble(f[i+1]),limit),
                checked(Double.parseDouble(f[i+2]),limit));
    }
}
