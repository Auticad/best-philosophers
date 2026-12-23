package it.bestphilosophers.map;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import it.bestphilosophers.content.Card;
import it.bestphilosophers.content.Sources;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Mappa 3D: ogni filosofo e ogni fallacia e' un punto, cioe' la media dei vettori dei suoi brani.
 * I legami storici (con fonte) e la somiglianza calcolata restano separati: la seconda non prova un'influenza.
 */
@RestController
public class MapController {

    private static final int NEIGHBOURS = 8;

    public record Node(String id, String type, String slug, String name, String group, double x, double y, double z) {
    }

    public record Similar(String a, String b, double similarity) {
    }

    public record Historical(String from, String to, String kind, String description, List<Card.Source> sources) {
    }

    /** semantic = false quando gli embedding non ci sono ancora: i punti si dispongono per epoca e famiglia. */
    public record Data(boolean semantic, List<Node> nodes, List<Similar> similar, List<Historical> historical) {
    }

    private final JdbcClient jdbc;
    private final Sources sources;

    public MapController(JdbcClient jdbc, Sources sources) {
        this.jdbc = jdbc;
        this.sources = sources;
    }

    private record Base(String id, String type, String slug, String name, String group) {
    }

    @GetMapping("/api/map")
    public Data map() {
        List<Base> base = new ArrayList<>(jdbc.sql("""
                        SELECT p.slug, p.name, e.name AS era FROM philosopher p JOIN era e ON e.id = p.era_id
                        WHERE p.content_hash IS NOT NULL ORDER BY e.position, p.position""")
                .query((rs, n) -> new Base("filosofo:" + rs.getString(1), "FILOSOFO", rs.getString(1), rs.getString(2), rs.getString(3))).list());
        base.addAll(jdbc.sql("SELECT slug, name, family FROM fallacy ORDER BY position")
                .query((rs, n) -> new Base("fallacia:" + rs.getString(1), "FALLACIA", rs.getString(1), rs.getString(2), rs.getString(3))).list());
        Map<String, double[]> vectors = new LinkedHashMap<>();
        jdbc.sql("SELECT node, avg(embedding)::text FROM passage WHERE embedding IS NOT NULL AND kind <> 'APPUNTO' GROUP BY node")
                .query((rs, n) -> vectors.put(rs.getString(1), unit(parse(rs.getString(2))))).list();
        boolean semantic = base.stream().allMatch(b -> vectors.containsKey(b.id()));

        List<Similar> similar = new ArrayList<>();
        double[][] pos;
        if (semantic) {
            double[][] v = base.stream().map(b -> vectors.get(b.id())).toArray(double[][]::new);
            pos = pca(v);
            for (int i = 0; i < v.length; i++) {
                final int a = i;
                double[] sim = new double[v.length];
                for (int j = 0; j < v.length; j++) {
                    sim[j] = dot(v[i], v[j]);
                }
                java.util.stream.IntStream.range(0, v.length).filter(j -> j != a).boxed()
                        .sorted(Comparator.comparingDouble((Integer j) -> sim[j]).reversed()).limit(NEIGHBOURS)
                        .forEach(j -> similar.add(new Similar(base.get(a).id(), base.get(j).id(), Math.round(sim[j] * 1000) / 1000.0)));
            }
        } else {
            pos = byGroup(base);
        }
        List<Node> nodes = new ArrayList<>();
        for (int i = 0; i < base.size(); i++) {
            Base b = base.get(i);
            nodes.add(new Node(b.id(), b.type(), b.slug(), b.name(), b.group(), pos[i][0], pos[i][1], pos[i][2]));
        }
        var historical = jdbc.sql("""
                        SELECT a.slug AS f, b.slug AS t, r.kind, r.description, r.source_keys
                        FROM relation r JOIN philosopher a ON a.id = r.from_id JOIN philosopher b ON b.id = r.to_id ORDER BY r.id""")
                .query((rs, n) -> new Object[]{rs.getString("f"), rs.getString("t"), rs.getString("kind"), rs.getString("description"),
                        Sources.strings(rs.getArray("source_keys"))}).list().stream()
                .map(o -> {
                    @SuppressWarnings("unchecked") List<String> keys = (List<String>) o[4];
                    return new Historical("filosofo:" + o[0], "filosofo:" + o[1], (String) o[2], (String) o[3], sources.of(keys));
                }).toList();
        return new Data(semantic, nodes, similar, historical);
    }

    /** Senza vettori: le epoche scendono lungo una spirale, le famiglie di fallacie stanno in un anello esterno. */
    private static double[][] byGroup(List<Base> base) {
        double[][] p = new double[base.size()][];
        long people = base.stream().filter(b -> b.type().equals("FILOSOFO")).count();
        for (int i = 0; i < p.length; i++) {
            boolean person = i < people;
            double t = person ? (double) i / Math.max(1, people - 1) : (double) (i - people) / Math.max(1, p.length - people);
            double angle = person ? t * Math.PI * 5 : t * Math.PI * 2;
            double r = person ? 0.55 : 1;
            p[i] = new double[]{r * Math.cos(angle), person ? 0.9 - 1.8 * t : 0.18 * Math.sin(angle * 3), r * Math.sin(angle)};
        }
        return p;
    }

    /** Le tre direzioni di massima varianza, trovate sulla matrice dei prodotti (n x n) con il metodo delle potenze. */
    static double[][] pca(double[][] v) {
        int n = v.length;
        int d = v[0].length;
        double[] mean = new double[d];
        for (double[] x : v) {
            for (int k = 0; k < d; k++) {
                mean[k] += x[k] / n;
            }
        }
        double[][] c = new double[n][d];
        for (int i = 0; i < n; i++) {
            for (int k = 0; k < d; k++) {
                c[i][k] = v[i][k] - mean[k];
            }
        }
        double[][] g = new double[n][n];
        for (int i = 0; i < n; i++) {
            for (int j = i; j < n; j++) {
                g[i][j] = g[j][i] = dot(c[i], c[j]);
            }
        }
        double[][] out = new double[n][3];
        for (int axis = 0; axis < 3; axis++) {
            double[] e = new double[n];
            for (int i = 0; i < n; i++) {
                e[i] = Math.sin(1 + i * (axis + 1.7));      // punto di partenza fisso: la mappa e' uguale a ogni apertura
            }
            double lambda = 0;
            for (int it = 0; it < 300; it++) {
                double[] next = new double[n];
                for (int i = 0; i < n; i++) {
                    next[i] = dot(g[i], e);
                }
                lambda = Math.sqrt(dot(next, next));
                if (lambda < 1e-12) {
                    break;
                }
                for (int i = 0; i < n; i++) {
                    e[i] = next[i] / lambda;
                }
            }
            double max = Arrays.stream(e).map(Math::abs).max().orElse(1);
            for (int i = 0; i < n; i++) {
                out[i][axis] = max == 0 ? 0 : e[i] / max;
                for (int j = 0; j < n; j++) {
                    g[i][j] -= lambda * e[i] * e[j];
                }
            }
        }
        return out;
    }

    private static double[] parse(String s) {
        return Arrays.stream(s.substring(1, s.length() - 1).split(",")).mapToDouble(Double::parseDouble).toArray();
    }

    private static double[] unit(double[] v) {
        double n = Math.sqrt(dot(v, v));
        return Arrays.stream(v).map(x -> n == 0 ? 0 : x / n).toArray();
    }

    private static double dot(double[] a, double[] b) {
        double s = 0;
        for (int i = 0; i < a.length; i++) {
            s += a[i] * b[i];
        }
        return s;
    }
}
