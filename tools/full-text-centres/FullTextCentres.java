import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.rocksdb.ColumnFamilyDescriptor;
import org.rocksdb.ColumnFamilyHandle;
import org.rocksdb.DBOptions;
import org.rocksdb.Options;
import org.rocksdb.ReadOptions;
import org.rocksdb.RocksDB;
import org.rocksdb.RocksIterator;

/**
 * THE CENTRES OF THE SITES' FULL-TEXT VECTORS, a constant of every site (owner, 2026-12-16: "the site is not added out of
 * nowhere: it is a constant of the SITE, not of the user's data"), computed here, outside the application, and kept in
 * the configuration its plugin carries — {@link #OUT} among its resources, read with every plugin's as the
 * application's configuration (`plugin.PluginConfiguration`) — with what it was computed of, not touched for a month.
 *
 * <p>Of every site of the data folder: the mean of the vectors of every window of every chapter encoded — read of the
 * store of the parts, opened read only beside the running application, one pass in the order of its files — and the
 * mean of the vectors of every text searched by meaning, read through the application's query of its databases
 * (`POST /api/database/query`, nothing written), {@link #PAGE} rows a request; each with the root of the mean square of
 * the vectors' distance from it, what a score of a window by its bits is scaled by.
 *
 * <p>Run from the root of the repository, the application running:
 *
 * <pre>
 * java -cp app/build/install/recommend4me/lib/rocksdbjni-*.jar tools/full-text-centres/FullTextCentres.java \
 *     data http://localhost:8095 bge-m3 bge-m3/256-127
 * </pre>
 *
 * the encoder of the texts' vectors and the encoder of the windows its windows' key, as the application names them.
 */
public class FullTextCentres {
    /** The texts' vectors a request reads. */
    static final int PAGE = 20_000;

    /** The least vectors a centre is computed of: a site of fewer has none of that kind. */
    static final int LEAST = 10;

    static final HttpClient HTTP = HttpClient.newHttpClient();

    /** The configuration of its plugin a site's centres are written to, among the plugin's resources. */
    static final String OUT = "recommend4me/full-text-centres.yaml";

    /** What the configuration begins with. */
    static final String HEAD = String.format(Locale.ROOT, """
            # THE CENTRES OF THE SITE'S FULL-TEXT VECTORS (docs/search.md, "The full-text vectors"), a constant of the site
            # (owner, 2026-12-16): computed by tools/full-text-centres on %s of all the vectors of the owner's data; not
            # touched for a month. Read with every plugin's configuration (plugin/PluginConfiguration).
            recommend4me:
              full-text:
                centres:
            """, LocalDate.now());

    public static void main(String[] args) throws Exception {
        Path data = Path.of(args[0]);
        String app = args[1];
        String encoder = args[2];
        String windowsId = args[3];
        RocksDB.loadLibrary();
        try (Stream<Path> sites = Files.list(data.resolve("sources"))) {
            for (Path site : sites.sorted().toList()) {
                String id = site.getFileName().toString();
                Path plugin = pluginOf(id);
                if (plugin == null) {
                    System.out.println(id + ": no plugin of it, skipped");
                    continue;
                }
                Mean chapters = windowsOf(site.resolve("parts"));
                Map<String, Mean> texts = textsOf(app, id, encoder);
                Path out = plugin.resolve("src/main/resources").resolve(OUT);
                Files.createDirectories(out.getParent());
                Files.writeString(out, HEAD + yaml(id, windowsId, chapters, texts), StandardCharsets.UTF_8);
                System.out.printf(Locale.ROOT, "%s -> %s%n  chapters: %s%n", id, chapters.told(chapters));
                texts.forEach((key, mean) -> System.out.printf(Locale.ROOT, "  %s: %s%n", key, mean.told(chapters)));
            }
        }
    }

    /** The plugin of the site [id]: the folder of `plugins` whose code names it its `ID`. */
    static Path pluginOf(String id) throws IOException {
        Pattern own = Pattern.compile("const val ID = \"" + Pattern.quote(id) + "\"");
        try (Stream<Path> plugins = Files.list(Path.of("plugins"))) {
            for (Path p : plugins.filter(p -> p.getFileName().toString().startsWith("source-")).toList()) {
                try (Stream<Path> files = Files.walk(p.resolve("src/main/kotlin"))) {
                    boolean names = files.filter(f -> f.toString().endsWith(".kt")).anyMatch(f -> {
                        try {
                            return own.matcher(Files.readString(f)).find();
                        } catch (IOException e) {
                            throw new IllegalStateException(e);
                        }
                    });
                    if (names) return p;
                }
            }
        }
        return null;
    }

    /** The mean of every window of every chapter of the store of the parts at [path], opened read only. */
    static Mean windowsOf(Path path) throws Exception {
        Mean mean = new Mean();
        if (!Files.isDirectory(path)) return mean;
        List<ColumnFamilyDescriptor> families = new ArrayList<>();
        int windows = -1;
        List<byte[]> names = RocksDB.listColumnFamilies(new Options(), path.toString());
        for (int i = 0; i < names.size(); i++) {
            families.add(new ColumnFamilyDescriptor(names.get(i)));
            if (new String(names.get(i), StandardCharsets.UTF_8).equals("windows")) windows = i;
        }
        if (windows < 0) return mean;
        List<ColumnFamilyHandle> handles = new ArrayList<>();
        long started = System.currentTimeMillis(), told = started;
        try (DBOptions options = new DBOptions();
                RocksDB db = RocksDB.openReadOnly(options, path.toString(), families, handles);
                ReadOptions read = new ReadOptions().setFillCache(false).setReadaheadSize(8 << 20);
                RocksIterator it = db.newIterator(handles.get(windows), read)) {
            for (it.seekToFirst(); it.isValid(); it.next()) {
                DataInputStream d = new DataInputStream(new ByteArrayInputStream(it.value()));
                int count = d.readInt();
                if (count > 0) mean.of++;
                for (int k = 0; k < count; k++) {
                    byte[] half = new byte[d.readInt()];
                    d.readFully(half);
                    ByteBuffer b = ByteBuffer.wrap(half).order(ByteOrder.LITTLE_ENDIAN);
                    float[] v = new float[half.length / 2];
                    for (int j = 0; j < v.length; j++) v[j] = Float.float16ToFloat(b.getShort());
                    mean.add(v);
                }
                if (System.currentTimeMillis() - told > 60_000) {
                    told = System.currentTimeMillis();
                    System.out.printf("  %s: %d windows of %d chapters in %d s%n", path, mean.n, mean.of, (told - started) / 1000);
                }
            }
            handles.forEach(ColumnFamilyHandle::close);
        }
        return mean;
    }

    /**
     * The mean of the vectors of every text searched by meaning of the site: [PAGE] a request, the items in the order of
     * the key — found by its first column — and the texts of the last item of a full page left to the next.
     */
    static Map<String, Mean> textsOf(String app, String site, String encoder) throws Exception {
        Map<String, Mean> mean = new TreeMap<>();
        long after = Long.MIN_VALUE;
        while (true) {
            List<List<String>> rows =
                    query(app, site, "SELECT ITEM_ID, TEXT_KEY, RAWTOHEX(VEC) FROM TEXT_VECTOR WHERE ITEM_ID > " + after
                            + " AND FULL_TEXT IS NOT NULL AND ENCODER = '" + encoder + "' ORDER BY ITEM_ID LIMIT " + PAGE);
            if (rows.size() < PAGE) {
                texts(mean, rows);
                return mean;
            }
            String last = rows.getLast().get(0);
            List<List<String>> whole = rows.stream().filter(r -> !r.get(0).equals(last)).toList();
            if (whole.isEmpty()) throw new IllegalStateException(site + ": an item of more texts than a page");
            texts(mean, whole);
            after = Long.parseLong(whole.getLast().get(0));
        }
    }

    /** The vectors of the [rows] — item, text, vector in hexadecimal — added to the means of their texts. */
    static void texts(Map<String, Mean> means, List<List<String>> rows) {
        for (List<String> row : rows) {
            Mean mean = means.computeIfAbsent(row.get(1), k -> new Mean());
            // Kept in a byte a number: the scale first, in half precision, then every number of -127..127 of it
            byte[] bytes = java.util.HexFormat.of().parseHex(row.get(2));
            float step = Float.float16ToFloat((short) ((bytes[0] & 0xFF) | (bytes[1] << 8))) / 127f;
            float[] v = new float[bytes.length - 2];
            for (int k = 0; k < v.length; k++) v[k] = bytes[2 + k] * step;
            mean.add(v);
            mean.of++;
        }
    }

    /** The rows of the [sql] of the site's database, every value as text. */
    static List<List<String>> query(String app, String site, String sql) throws Exception {
        String body = "{\"database\":\"" + site + "/source\",\"sql\":\"" + sql + "\",\"limit\":100000}";
        HttpResponse<String> r = HTTP.send(
                HttpRequest.newBuilder(URI.create(app + "/api/database/query"))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        String json = r.body();
        if (json.contains("\"error\":\"")) throw new IllegalStateException(site + ": " + json);
        // The values are numbers and hexadecimal digits alone: no quote nor bracket inside one
        String all = json.substring(json.indexOf("\"rows\":[") + "\"rows\":[".length(), json.indexOf("],\"truncated\""));
        List<List<String>> rows = new ArrayList<>();
        Matcher row = Pattern.compile("\\[([^\\]]*)\\]").matcher(all);
        Pattern value = Pattern.compile("\"([^\"]*)\"");
        while (row.find()) {
            List<String> values = new ArrayList<>();
            Matcher v = value.matcher(row.group(1));
            while (v.find()) values.add(v.group(1));
            rows.add(values);
        }
        return rows;
    }

    /** The configuration of the site's centres, what they were computed of told above them. */
    static String yaml(String site, String windowsId, Mean chapters, Map<String, Mean> texts) {
        StringBuilder s = new StringBuilder();
        s.append(String.format(Locale.ROOT, "      # %s: %d windows of all %d chapters encoded", site, chapters.n, chapters.of));
        texts.forEach((key, mean) -> s.append(String.format(Locale.ROOT, ", %d texts \"%s\"", mean.n, key)));
        s.append("\n      \"[").append(site).append("]\":\n");
        s.append("        computed: \"").append(LocalDate.now()).append("\"\n");
        s.append("        encoders:\n");
        s.append("          \"[").append(windowsId).append("]\":\n");
        if (chapters.enough()) s.append("            chapters:\n").append(chapters.yaml("              "));
        if (texts.values().stream().anyMatch(Mean::enough)) s.append("            texts:\n");
        texts.forEach((key, mean) -> {
            if (mean.enough()) s.append("              \"[").append(key).append("]\":\n").append(mean.yaml("                "));
        });
        return s.toString();
    }

    /** The mean of vectors of unit length and their spread around it. */
    static class Mean {
        double[] sum;
        double squares;
        int n;
        /** What the vectors were of: chapters, texts. */
        int of;

        void add(float[] v) {
            double norm = 0;
            for (float x : v) norm += x * x;
            norm = Math.sqrt(norm);
            if (norm == 0) return;
            if (sum == null) sum = new double[v.length];
            for (int i = 0; i < v.length; i++) sum[i] += v[i] / norm;
            squares += 1;
            n++;
        }

        boolean enough() {
            return n >= LEAST;
        }

        double[] centre() {
            double[] c = new double[sum.length];
            for (int i = 0; i < c.length; i++) c[i] = sum[i] / n;
            return c;
        }

        /** The root of the mean square of the vectors' distance from the centre: of unit vectors, 1 - |centre|^2. */
        double spread() {
            if (!enough()) return Double.NaN;
            double c2 = 0;
            for (double x : centre()) c2 += x * x;
            return Math.sqrt(Math.max(0, squares / n - c2));
        }

        /** How many vectors, their spread, and how far from the [other]'s centre. */
        String told(Mean other) {
            if (!enough()) return n + " vectors, too few";
            String apart = other != this && other.enough() ? String.format(Locale.ROOT, ", %.3f from the chapters'", distance(other)) : "";
            return String.format(Locale.ROOT, "%d vectors, spread %.3f%s", n, spread(), apart);
        }

        double distance(Mean other) {
            double[] a = centre(), b = other.centre();
            double d = 0;
            for (int i = 0; i < a.length; i++) d += (a[i] - b[i]) * (a[i] - b[i]);
            return Math.sqrt(d);
        }

        String yaml(String indent) {
            StringBuilder s = new StringBuilder();
            s.append(indent).append(String.format(Locale.ROOT, "spread: %.5f%n", spread()));
            s.append(indent).append("centre: [");
            double[] c = centre();
            for (int i = 0; i < c.length; i++) {
                if (i > 0) s.append(i % 16 == 0 ? ",\n" + indent + "  " : ", ");
                s.append(String.format(Locale.ROOT, "%.5f", c[i]));
            }
            return s.append("]\n").toString();
        }
    }
}
