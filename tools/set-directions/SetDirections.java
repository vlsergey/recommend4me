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
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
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
 * THE DIRECTIONS OF THE SETS, a constant of every content type and kind of set (owner, 2026-12-16: "a constant of the
 * type and the field"), computed here, outside the application, and kept in its own configuration — {@link #OUT} among
 * its resources, read with every plugin's (`plugin.PluginConfiguration`) — with what it was computed of, not touched
 * for a month: what the application's `setvector.SetDirections` reads.
 *
 * <p>Of every content type, of every kind of set: a sample of at most {@link #SAMPLE} of the members of the sets of
 * every site of the type, each site its share of its members — the vectors of the reviews encoded already, read of the store of the parts of
 * the site, opened read only beside the running application, one pass in the order of its files; the screenshots'
 * through the application's query of its databases (`POST /api/database/query`, nothing written) — and of the sample
 * its centre, its first {@link #DIRECTIONS} principal components by orthogonal iteration on its covariance, and the
 * spread along each.
 *
 * <p>Run from the root of the repository, the application running:
 *
 * <pre>
 * java --enable-native-access=ALL-UNNAMED -cp app/build/install/recommend4me/lib/rocksdbjni-*.jar \
 *     tools/set-directions/SetDirections.java \
 *     data http://localhost:8095 bge-m3 siglip2-so400m-patch16-naflex-256
 * </pre>
 *
 * the encoder of the texts and the encoder of the pictures, as the application names them. The application's
 * migration of the version that brings them asks every set made by those of before to be made again.
 */
public class SetDirections {
    /** The members a kind's directions are computed of at most: memory, not meaning. */
    static final int SAMPLE = 20_000;

    /** The directions of every kind, the length of what a set gives the quantiles of. */
    static final int DIRECTIONS = 32;

    /** The least squared norm a vector is divided by: one of nought stays nought rather than not a number. */
    static final double LEAST_SQUARED_NORM = 1e-24;

    static final HttpClient HTTP = HttpClient.newHttpClient();

    /** The configuration the directions are written to, among the application's resources. */
    static final Path OUT = Path.of("app/src/main/resources/recommend4me/set-directions.yaml");

    public static void main(String[] args) throws Exception {
        Path data = Path.of(args[0]);
        String app = args[1];
        String textEncoder = args[2];
        String imageEncoder = args[3];
        RocksDB.loadLibrary();
        Map<String, List<String>> types = typesOfSites(data);
        Instant computed = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        StringBuilder yaml = new StringBuilder(String.format(Locale.ROOT, """
                # THE DIRECTIONS OF THE SETS (setvector/SetDirections.kt), a constant of every content type and kind of set
                # (owner, 2026-12-16): computed by tools/set-directions on %s of the owner's data; not touched for a
                # month. Every vector in half precision, little-endian, in Base64. Read with every plugin's configuration
                # (plugin/PluginConfiguration).
                recommend4me:
                  set-directions:
                    types:
                """, computed));
        for (Map.Entry<String, List<String>> type : types.entrySet()) {
            Map<String, Map<String, Directions>> encoders = new TreeMap<>();
            Directions reviews = fitted(type.getKey() + " reviews", reviewsOf(data, type.getValue(), textEncoder));
            if (reviews != null) encoders.computeIfAbsent(textEncoder, k -> new TreeMap<>()).put("reviews", reviews);
            Directions screens = fitted(type.getKey() + " screens", screensOf(app, type.getValue(), imageEncoder));
            if (screens != null) encoders.computeIfAbsent(imageEncoder, k -> new TreeMap<>()).put("screens", screens);
            if (encoders.isEmpty()) continue;
            yaml.append("      \"[").append(type.getKey()).append("]\":\n");
            yaml.append("        computed: \"").append(computed).append("\"\n");
            yaml.append("        encoders:\n");
            encoders.forEach((encoder, kinds) -> {
                yaml.append("          \"[").append(encoder).append("]\":\n");
                kinds.forEach((kind, d) -> yaml.append("            ").append(kind).append(":\n").append(d.yaml("              ")));
            });
        }
        Files.createDirectories(OUT.getParent());
        Files.writeString(OUT, yaml, StandardCharsets.UTF_8);
        System.out.println("-> " + OUT);
    }

    /** The sites of the data folder by their content type, as their plugins' code tells it. */
    static Map<String, List<String>> typesOfSites(Path data) throws IOException {
        Pattern idOf = Pattern.compile("const val ID = \"([^\"]+)\"");
        Pattern typeOf = Pattern.compile("override val contentType = \"([^\"]+)\"");
        Map<String, String> typeOfSite = new TreeMap<>();
        try (Stream<Path> plugins = Files.list(Path.of("plugins"))) {
            for (Path p : plugins.filter(p -> p.getFileName().toString().startsWith("source-")).toList()) {
                String id = null, type = null;
                try (Stream<Path> files = Files.walk(p.resolve("src/main/kotlin"))) {
                    for (Path f : files.filter(f -> f.toString().endsWith(".kt")).toList()) {
                        String code = Files.readString(f);
                        Matcher i = idOf.matcher(code), t = typeOf.matcher(code);
                        if (id == null && i.find()) id = i.group(1);
                        if (type == null && t.find()) type = t.group(1);
                    }
                }
                if (id != null && type != null) typeOfSite.put(id, type);
            }
        }
        Map<String, List<String>> sites = new TreeMap<>();
        try (Stream<Path> folders = Files.list(data.resolve("sources"))) {
            for (Path site : folders.sorted().toList()) {
                String id = site.getFileName().toString();
                String type = typeOfSite.get(id);
                if (type == null) System.out.println(id + ": no plugin of it, skipped");
                else sites.computeIfAbsent(type, k -> new ArrayList<>()).add(id);
            }
        }
        return sites;
    }

    /**
     * The sample of the reviews' vectors by the [encoder] of the [sites]: of each, a sample of its own drawn as its
     * store is read and how many it has, each then giving its share.
     */
    static List<float[]> reviewsOf(Path data, List<String> sites, String encoder) throws Exception {
        Map<String, Drawn> drawn = new LinkedHashMap<>();
        for (String site : sites) drawn.put(site, reviewsOf(data.resolve("sources").resolve(site).resolve("parts"), encoder));
        return shared(drawn);
    }

    /** Of the store of the parts at [path], opened read only, the reviews' vectors by the [encoder], drawn. */
    static Drawn reviewsOf(Path path, String encoder) throws Exception {
        Drawn drawn = new Drawn(path.hashCode());
        if (!Files.isDirectory(path)) return drawn;
        List<ColumnFamilyDescriptor> families = new ArrayList<>();
        int vectors = -1;
        List<byte[]> names = RocksDB.listColumnFamilies(new Options(), path.toString());
        for (int i = 0; i < names.size(); i++) {
            families.add(new ColumnFamilyDescriptor(names.get(i)));
            if (new String(names.get(i), StandardCharsets.UTF_8).equals("reviewVector")) vectors = i;
        }
        if (vectors < 0) return drawn;
        // The keys of the encoder's vectors: its id, a byte of nought, the item and the review
        byte[] from = (encoder + "\0").getBytes(StandardCharsets.UTF_8);
        byte[] to = (encoder + "\1").getBytes(StandardCharsets.UTF_8);
        List<ColumnFamilyHandle> handles = new ArrayList<>();
        try (DBOptions options = new DBOptions();
                RocksDB db = RocksDB.openReadOnly(options, path.toString(), families, handles);
                ReadOptions read = new ReadOptions().setFillCache(false).setReadaheadSize(8 << 20);
                RocksIterator it = db.newIterator(handles.get(vectors), read)) {
            for (it.seek(from); it.isValid() && Arrays.compareUnsigned(it.key(), to) < 0; it.next()) {
                drawn.offer(() -> bytesVector(it.value()));
            }
            handles.forEach(ColumnFamilyHandle::close);
        }
        System.out.printf(Locale.ROOT, "  %s: %d reviews' vectors%n", path, drawn.count);
        return drawn;
    }

    /** A review's vector as its store keeps it: the key of its text, then its scale in half precision, then a byte a number. */
    static float[] bytesVector(byte[] value) {
        int at = Long.BYTES;
        float step = Float.float16ToFloat((short) ((value[at] & 0xFF) | (value[at + 1] << 8))) / 127f;
        float[] v = new float[value.length - at - 2];
        for (int k = 0; k < v.length; k++) v[k] = value[at + 2 + k] * step;
        return v;
    }

    /** The sample of the screenshots' vectors by the [encoder] of the [sites], each its share. */
    static List<float[]> screensOf(String app, List<String> sites, String encoder) throws Exception {
        String of = " FROM PICTURE WHERE POSITION > 0 AND VEC IS NOT NULL AND ENCODER = '" + encoder + "'";
        Map<String, Long> counts = new LinkedHashMap<>();
        for (String site : sites) counts.put(site, Long.parseLong(query(app, site, "SELECT COUNT(*)" + of).getFirst().getFirst()));
        long total = counts.values().stream().mapToLong(Long::longValue).sum();
        List<float[]> sample = new ArrayList<>();
        for (Map.Entry<String, Long> c : counts.entrySet()) {
            long n = total <= SAMPLE ? c.getValue() : SAMPLE * c.getValue() / total;
            if (n == 0) continue;
            for (List<String> row : query(app, c.getKey(), "SELECT RAWTOHEX(VEC)" + of + " ORDER BY RAND() LIMIT " + n)) {
                ByteBuffer b = ByteBuffer.wrap(HexFormat.of().parseHex(row.getFirst())).order(ByteOrder.LITTLE_ENDIAN);
                float[] v = new float[b.remaining() / 2];
                for (int k = 0; k < v.length; k++) v[k] = Float.float16ToFloat(b.getShort());
                sample.add(v);
            }
            System.out.printf(Locale.ROOT, "  %s: %d screenshots of %d%n", c.getKey(), n, c.getValue());
        }
        return sample;
    }

    /** Of every site's [drawn] sample its share: all while the sites have no more than [SAMPLE] in all. */
    static List<float[]> shared(Map<String, Drawn> drawn) {
        long total = drawn.values().stream().mapToLong(d -> d.count).sum();
        List<float[]> sample = new ArrayList<>();
        for (Drawn d : drawn.values()) {
            int n = (int) (total <= SAMPLE ? d.count : SAMPLE * d.count / total);
            sample.addAll(d.kept.subList(0, Math.min(n, d.kept.size())));
        }
        return sample;
    }

    /** A sample of at most [SAMPLE] of what is offered, each as likely as another (reservoir sampling), and how many were. */
    static class Drawn {
        final List<float[]> kept = new ArrayList<>();
        final Random random;
        long count;

        Drawn(long seed) {
            random = new Random(seed);
        }

        void offer(java.util.function.Supplier<float[]> vector) {
            count++;
            if (kept.size() < SAMPLE) kept.add(vector.get());
            else {
                long at = (long) (random.nextDouble() * count);
                if (at < SAMPLE) kept.set((int) at, vector.get());
            }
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

    /** The directions of the [sample], told by [what]; none of fewer than two members: one has no spread. */
    static Directions fitted(String what, List<float[]> sample) {
        if (sample.size() < 2) {
            System.out.println(what + ": " + sample.size() + " members, none computed");
            return null;
        }
        long started = System.currentTimeMillis();
        Directions d = Directions.of(sample, Math.min(DIRECTIONS, sample.size() - 1));
        System.out.printf(Locale.ROOT, "%s: %d directions of %d members in %d s, spread %.4f .. %.4f%n", what,
                d.directions.length, sample.size(), (System.currentTimeMillis() - started) / 1000, d.scales[0],
                d.scales[d.scales.length - 1]);
        return d;
    }

    /** The centre of a sample, its principal components, the widest first, and the spread along each. */
    record Directions(float[] centre, double[][] directions, float[] scales, int members) {

        /** Of the [sample], its first [count] principal components by orthogonal iteration on its covariance. */
        static Directions of(List<float[]> sample, int count) {
            int d = sample.getFirst().length;
            int n = sample.size();
            float[] centre = new float[d];
            for (float[] v : sample) for (int k = 0; k < d; k++) centre[k] += v[k] / n;
            // The covariance, its upper half summed and mirrored: d × d of the centred members
            double[][] c = new double[d][d];
            double[] x = new double[d];
            for (float[] v : sample) {
                for (int k = 0; k < d; k++) x[k] = v[k] - centre[k];
                for (int i = 0; i < d; i++) {
                    double xi = x[i];
                    double[] row = c[i];
                    for (int j = i; j < d; j++) row[j] += xi * x[j];
                }
            }
            for (int i = 0; i < d; i++) for (int j = 0; j < i; j++) c[i][j] = c[j][i];
            Random random = new Random(0);
            double[][] q = new double[count][d];
            for (double[] v : q) for (int k = 0; k < d; k++) v[k] = random.nextDouble() - 0.5;
            orthonormalise(q);
            double moved = Double.MAX_VALUE;
            while (true) {
                double[][] next = times(c, q);
                orthonormalise(next);
                double move = moveOf(next, q);
                q = next;
                if (move >= moved) break;
                moved = move;
            }
            // The spread along each: √(qᵀCq / n)
            double[][] cq = times(c, q);
            float[] scales = new float[count];
            for (int s = 0; s < count; s++) {
                double r = 0;
                for (int k = 0; k < d; k++) r += q[s][k] * cq[s][k];
                scales[s] = (float) Math.sqrt(Math.max(r / n, 1e-12));
            }
            return new Directions(centre, q, scales, n);
        }

        /** C·q of every component. */
        static double[][] times(double[][] c, double[][] q) {
            double[][] out = new double[q.length][c.length];
            for (int s = 0; s < q.length; s++)
                for (int i = 0; i < c.length; i++) {
                    double r = 0;
                    double[] row = c[i];
                    for (int k = 0; k < row.length; k++) r += row[k] * q[s][k];
                    out[s][i] = r;
                }
            return out;
        }

        /** A step's move: the largest change of a component, its sign as the previous one's. */
        static double moveOf(double[][] next, double[][] q) {
            double move = 0;
            for (int s = 0; s < q.length; s++) {
                double dot = 0;
                for (int k = 0; k < q[s].length; k++) dot += next[s][k] * q[s][k];
                double sign = dot < 0 ? -1 : 1;
                for (int k = 0; k < q[s].length; k++) move = Math.max(move, Math.abs(next[s][k] - sign * q[s][k]));
            }
            return move;
        }

        /** Gram–Schmidt, in place, in order: the first vector keeps its direction. */
        static void orthonormalise(double[][] vs) {
            for (int i = 0; i < vs.length; i++) {
                for (int j = 0; j < i; j++) {
                    double dot = 0;
                    for (int k = 0; k < vs[i].length; k++) dot += vs[i][k] * vs[j][k];
                    for (int k = 0; k < vs[i].length; k++) vs[i][k] -= dot * vs[j][k];
                }
                double norm = 0;
                for (double v : vs[i]) norm += v * v;
                norm = Math.sqrt(Math.max(norm, LEAST_SQUARED_NORM));
                for (int k = 0; k < vs[i].length; k++) vs[i][k] /= norm;
            }
        }

        /** As the configuration keeps it, what it was computed of told above it. */
        String yaml(String indent) {
            StringBuilder s = new StringBuilder();
            s.append(indent).append("# of ").append(members).append(" members\n");
            s.append(indent).append("centre: \"").append(half(centre)).append("\"\n");
            s.append(indent).append("directions:\n");
            for (double[] v : directions) {
                float[] f = new float[v.length];
                for (int k = 0; k < v.length; k++) f[k] = (float) v[k];
                s.append(indent).append("  - \"").append(half(f)).append("\"\n");
            }
            s.append(indent).append("scales: [");
            for (int i = 0; i < scales.length; i++) s.append(i > 0 ? ", " : "").append(String.format(Locale.ROOT, "%.6g", scales[i]));
            return s.append("]\n").toString();
        }

        /** The vector in half precision, little-endian, in Base64. */
        static String half(float[] v) {
            ByteBuffer b = ByteBuffer.allocate(v.length * 2).order(ByteOrder.LITTLE_ENDIAN);
            for (float x : v) b.putShort(Float.floatToFloat16(x));
            return Base64.getEncoder().encodeToString(b.array());
        }
    }
}
