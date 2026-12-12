package night.touch;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipEntry;

/** Only reads documents the user explicitly selected. Saves and executables are never unpacked. */
final class GameFiles {
    private final ContentResolver resolver;
    private final File game, settings, cache;
    private final boolean bundled;
    private final android.content.res.AssetManager assets;

    private static native String readTitle(String source, String target);

    GameFiles(Context context) {
        resolver = context.getContentResolver();
        assets = context.getAssets();
        cache = new File(context.getCacheDir(), "title");
        boolean found;
        try (android.content.res.AssetFileDescriptor ignored = assets.openFd("th08.dat")) {
            found = true;
        } catch (IOException noBundle) { found = false; }
        bundled = found;
        File internal = new File(context.getFilesDir(), "game");
        File appFiles = context.getExternalFilesDir(null);
        File external = appFiles == null ? null : new File(appFiles, "game");
        game = !bundled && !available(internal, "th08") && external != null && available(external,"th08")
                ? external : internal;
        settings = new File(context.getFilesDir(), "port.cfg");
    }

    private static boolean available(File dir, String stem) {
        return new File(dir, stem + ".dat").length() > 0 || new File(dir, stem + ".pak").length() > 0;
    }
    boolean ready() { return bundled || available(game, "th08"); }
    boolean music() { return usingBundle() || available(game, "thbgm"); }
    private boolean usingBundle() { return bundled && !available(game, "th08"); }

    // Cache the two background images, original menu sheets and three short interface sounds.
    File loadArtwork() throws IOException {
        File source = new File(game,"th08.pak");
        if (!source.exists()) source = new File(game,"th08.dat");
        File out = new File(cache, usingBundle() ? "bundled-v2" :
                "import-" + source.length() + "-" + source.lastModified());
        File stamp = new File(out,"ready");
        if (stamp.isFile() && new File(out,"layer1.png").length() > 0) return out;
        Files.createDirectories(out.toPath());
        if (usingBundle()) {
            for (String file : new String[]{"title00.png","select00.png","layer0.png","layer1.png",
                    "se_select00.wav","se_ok00.wav","se_cancel00.wav"}) {
                try (InputStream stream = assets.open("title/"+file)) {
                    copyLimited(stream, new File(out,file), 32L << 20);
                }
            }
        } else {
            System.loadLibrary("th08");
            String issue = readTitle(game.getAbsolutePath(), out.getAbsolutePath());
            if (!issue.isEmpty()) throw new IOException("读取标题资源失败，请重新导入游戏数据");
        }
        stamp.createNewFile();
        return out;
    }

    // Preserve unrelated engine settings and comments.
    void save(int sensitivity, boolean right, boolean free, boolean toggle, boolean fire, boolean unlock, boolean smooth, int selection) throws IOException {
        Map<String,String> values = new LinkedHashMap<>();
        values.put("language", "ru"); // This engine stores its Chinese interface in the ru slot.
        values.put("game_text", "zh-hans");
        values.put("touch", "on");
        values.put("touch_move", "drag");
        values.put("touch_sens", String.valueOf(sensitivity));
        values.put("touch_handed", right ? "right" : "left");
        values.put("cheat_move", free ? "on" : "off");
        values.put("touch_focus", toggle ? "toggle" : "hold");
        values.put("touch_autofire", fire ? "on" : "off");
        StringBuilder cfg = new StringBuilder();
        if (settings.isFile()) {
            for (String line : Files.readAllLines(settings.toPath(), StandardCharsets.UTF_8)) {
                if (!values.containsKey(line.split("=", 2)[0].trim())) cfg.append(line).append('\n');
            }
        }
        for (Map.Entry<String,String> e : values.entrySet())
            cfg.append(e.getKey()).append(" = ").append(e.getValue()).append('\n');
        writeConfig(settings, cfg.toString());
        // The engine consumes this setting at launch and keeps unlock sessions out of normal scores.
        writeConfig(new File(settings.getParentFile(), "launch.cfg"),
                "unlock = " + (unlock ? "on" : "off") + "\n" +
                "touch_smooth = " + (smooth ? "on" : "off") + "\n" +
                "touch_start = " + selection + "\n");
    }

    private static void writeConfig(File file, String cfg) throws IOException {
        AtomicFile atomic = new AtomicFile(file);
        FileOutputStream out = atomic.startWrite();
        try {
            out.write(cfg.toString().getBytes(StandardCharsets.UTF_8));
            atomic.finishWrite(out);
        } catch (IOException ex) {
            atomic.failWrite(out);
            throw ex;
        }
    }

    private String fileName(Uri uri) throws IOException {
        try (Cursor c = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst() && !c.isNull(0)) return c.getString(0).toLowerCase(Locale.ROOT);
        }
        throw new IOException("无法读取文件名，请从系统文件管理器选择。");
    }

    private static boolean accepted(String name) {
        return name.equals("th08.dat") || name.equals("thbgm.dat")
                || name.equals("th08.pak") || name.equals("thbgm.pak");
    }

    void importFiles(List<Uri> documents) throws IOException {
        Files.createDirectories(game.toPath());
        Map<String, File> pending = new LinkedHashMap<>();
        try {
            for (Uri document : documents) {
                String name = fileName(document);
                try (InputStream source = resolver.openInputStream(document)) {
                    if (source == null) throw new IOException("无法打开所选文件");
                    if (name.endsWith(".zip")) {
                        // Use a seekable copy so unrelated entries are never inflated. ZIP names may
                        // be from the Windows Japanese code page. Our two targets have ASCII names.
                        File archive = File.createTempFile("selected-", ".zip", game);
                        try {
                            copyLimited(source, archive, 1536L << 20);
                            try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(archive, StandardCharsets.ISO_8859_1)) {
                                Enumeration<? extends ZipEntry> entries = zip.entries();
                                while (entries.hasMoreElements()) {
                                    ZipEntry e = entries.nextElement();
                                    String path = e.getName().replace('\\','/');
                                    String entry = path.substring(path.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
                                    if (!e.isDirectory() && accepted(entry)) {
                                        try (InputStream in = zip.getInputStream(e)) {
                                            stage(pending, entry, in);
                                        }
                                    }
                                }
                            }
                        } finally { archive.delete(); }
                    } else if (accepted(name)) {
                        stage(pending, name, source);
                    }
                }
            }
            if (pending.isEmpty()) throw new IOException("请选择 th08.dat、thbgm.dat 或包含它们的 ZIP。");
            for (Map.Entry<String,File> item : pending.entrySet()) {
                File dst = new File(game, item.getKey());
                Files.move(item.getValue().toPath(), dst.toPath(),
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            for (File temp : pending.values()) temp.delete();
        }
    }

    private void stage(Map<String,File> pending, String name, InputStream source) throws IOException {
        if (pending.containsKey(name)) throw new IOException("同名数据有多份，请只选一个版本");
        File temp = File.createTempFile("part-", ".tmp", game);
        pending.put(name,temp);
        copyLimited(source, temp, name.startsWith("th08") ? 256L << 20 : 768L << 20);
        if (temp.length() < 1024) throw new IOException("文件不完整，请重新选择");
        if (name.equals("th08.dat")) {
            try (DataInputStream header = new DataInputStream(new FileInputStream(temp))) {
                if (header.readInt() != 0x5042475a) throw new IOException("th08.dat 格式不正确");
            }
        }
    }

    private static void copyLimited(InputStream in, File dst, long max) throws IOException {
        byte[] chunk = new byte[131072];
        long total = 0;
        try (FileOutputStream out = new FileOutputStream(dst)) {
            int n;
            while ((n = in.read(chunk)) != -1) {
                if ((total += n) > max) throw new IOException("文件过大，请检查所选数据");
                out.write(chunk, 0, n);
            }
            out.getFD().sync();
        }
    }
}
