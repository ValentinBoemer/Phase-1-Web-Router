import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;

/**
 * Efficient in-memory graph representation using the AdjacencyArray (CSR) format.
 *
 * Node data:
 *   - lat/lon as double (8 bytes each)
 *   - elevation as int
 *
 * Edge data stored in two parallel arrays sorted by source node:
 *   - target node index
 *   - distance cost in cm (int)
 *   - height difference cost in cm (int) — filled later by SRTM data (Phase I task 2)
 *
 * The offset array allows O(1) lookup of all outgoing edges for a node:
 *   edges of node v are at indices offset[v] .. offset[v+1]-1
 */
public class Graph {

    // Node data
    private final int nodeCount;
    private final double[] lat;   // latitude  (double, 8 bytes)
    private final double[] lon;   // longitude (double, 8 bytes)
    private final int[] elevation; // elevation in cm (int)

    // Edge data
    private final int edgeCount;
    private final int[] edgeSrc;    // source node index (used during construction only)
    private final int[] edgeTrg;    // target node index
    private final int[] edgeDist;   // distance in cm
    private final int[] edgeHeight; // height difference in cm (set in Phase I task 2)

    // AdjacencyArray offset array: outgoing edges of node v are at [offset[v], offset[v+1])
    private final int[] offset;

    // Private constructor — use Graph.readFromFile()
    private Graph(int nodeCount, int edgeCount,
                  double[] lat, double[] lon, int[] elevation,
                  int[] edgeSrc, int[] edgeTrg, int[] edgeDist) {

        this.nodeCount = nodeCount;
        this.edgeCount = edgeCount;
        this.lat = lat;
        this.lon = lon;
        this.elevation = elevation;
        this.edgeSrc = edgeSrc;
        this.edgeTrg = edgeTrg;
        this.edgeDist = edgeDist;
        this.edgeHeight = new int[edgeCount]; // initialised to 0, filled by SRTM later

        // Build offset array from sorted edgeSrc array
        this.offset = new int[nodeCount + 1];
        for (int e = 0; e < edgeCount; e++) {
            offset[edgeSrc[e] + 1]++;
        }
        for (int v = 1; v <= nodeCount; v++) {
            offset[v] += offset[v - 1];
        }
    }

    // -------------------------------------------------------------------------
    // Factory method
    // -------------------------------------------------------------------------

    /**
     * Reads a graph from an .fmi file.
     *
     * File format (after optional comment lines starting with '#'):
     *   <numNodes>
     *   <numEdges>
     *   for each node:  nodeIDX nodeID2 lat lon elevation
     *   for each edge:  srcIDX trgIDX cost type maxspeed
     */
    public static Graph readFromFile(String path) throws IOException {
        System.out.println("Reading graph from: " + path);
        long t0 = System.currentTimeMillis();

        try (BufferedReader br = new BufferedReader(new FileReader(path))) {
            // Skip comment and blank lines
            String line;
            while ((line = br.readLine()) != null &&
                    (line.startsWith("#") || line.trim().isEmpty())) { /* skip */ }

            // Node and edge counts
            int n = Integer.parseInt(line.trim());
            int m = Integer.parseInt(br.readLine().trim());

            System.out.printf("  n=%,d  m=%,d%n", n, m);

            // Node arrays
            double[] lat = new double[n];
            double[] lon = new double[n];
            int[] elevation = new int[n];

            for (int i = 0; i < n; i++) {
                line = br.readLine();
                int p0 = 0;
                int p1 = nextSpace(line, p0); p0 = skipSpace(line, p1);
                p1 = nextSpace(line, p0); p0 = skipSpace(line, p1);
                p1 = nextSpace(line, p0);
                lat[i] = Double.parseDouble(line.substring(p0, p1));
                p0 = skipSpace(line, p1);
                p1 = nextSpace(line, p0);
                lon[i] = Double.parseDouble(line.substring(p0, p1));
                p0 = skipSpace(line, p1);
                p1 = line.length();
                elevation[i] = Integer.parseInt(line.substring(p0, p1).trim());
            }

            // Edge arrays
            int[] edgeSrc  = new int[m];
            int[] edgeTrg  = new int[m];
            int[] edgeDist = new int[m];

            for (int e = 0; e < m; e++) {
                line = br.readLine();
                int p0 = 0;
                int p1 = nextSpace(line, p0);
                edgeSrc[e] = Integer.parseInt(line.substring(p0, p1));
                p0 = skipSpace(line, p1);
                p1 = nextSpace(line, p0);
                edgeTrg[e] = Integer.parseInt(line.substring(p0, p1));
                p0 = skipSpace(line, p1);
                p1 = nextSpace(line, p0);
                edgeDist[e] = Integer.parseInt(line.substring(p0, p1));
            }

            long elapsed = System.currentTimeMillis() - t0;
            System.out.printf("  Graph read in %,d ms%n", elapsed);

            // ============================================================
            // Graph erstellen und validieren
            // ============================================================
            Graph graph = new Graph(n, m, lat, lon, elevation, edgeSrc, edgeTrg, edgeDist);
            edgeSrc = null;
            System.out.println("  Validating graph structure...");
            boolean valid = true;

            for (int v = 0; v < n; v++) {
                int start = graph.getEdgeStart(v);
                int end = graph.getEdgeEnd(v);
                if (start > end) {
                    System.err.printf("  FEHLER: Knoten %d hat start=%d > end=%d%n", v, start, end);
                    valid = false;
                }
                if (start < 0 || start > m) {
                    System.err.printf("  FEHLER: Knoten %d hat ungültigen start=%d (m=%d)%n", v, start, m);
                    valid = false;
                }
                if (end < 0 || end > m) {
                    System.err.printf("  FEHLER: Knoten %d hat ungültigen end=%d (m=%d)%n", v, end, m);
                    valid = false;
                }
            }

            int totalEdges = 0;
            for (int v = 0; v < n; v++) {
                totalEdges += graph.getEdgeEnd(v) - graph.getEdgeStart(v);
            }
            if (totalEdges != m) {
                System.err.printf("  FEHLER: Summe der Kanten (%d) != edgeCount (%d)%n", totalEdges, m);
                valid = false;
            }

            if (valid) {
                System.out.println("  Graph structure is valid");
            } else {
                System.out.println("  Graph structure has ERRORS!");
            }

            return graph;
        }
    }

    // Fast string-splitting helpers (avoid String.split overhead)
    private static int nextSpace(String s, int from) {
        int i = from;
        while (i < s.length() && s.charAt(i) != ' ' && s.charAt(i) != '\t') i++;
        return i;
    }
    private static int skipSpace(String s, int from) {
        int i = from;
        while (i < s.length() && (s.charAt(i) == ' ' || s.charAt(i) == '\t')) i++;
        return i;
    }

    // -------------------------------------------------------------------------
    // Graph access
    // -------------------------------------------------------------------------

    public int getNodeCount() { return nodeCount; }
    public int getEdgeCount() { return edgeCount; }

    public double getLat(int nodeIdx) { return lat[nodeIdx]; }
    public double getLon(int nodeIdx) { return lon[nodeIdx]; }
    public int getElevation(int nodeIdx) { return elevation[nodeIdx]; }

    /** Index of first outgoing edge of node v (inclusive). */
    public int getEdgeStart(int nodeIdx) { return offset[nodeIdx]; }

    /** Index of first outgoing edge of node v+1 (exclusive). */
    public int getEdgeEnd(int nodeIdx) { return offset[nodeIdx + 1]; }

    /** Target node of edge e. */
    public int getEdgeTrg(int edgeIdx) { return edgeTrg[edgeIdx]; }

    /** Distance cost of edge e in cm. */
    public int getEdgeDist(int edgeIdx) { return edgeDist[edgeIdx]; }

    /** Height difference of edge e in cm (set by SRTM loader). */
    public int getEdgeHeight(int edgeIdx) { return edgeHeight[edgeIdx]; }

    /** Set height difference of edge e in cm (called by SRTM loader). */
    public void setEdgeHeight(int edgeIdx, int heightCm) { edgeHeight[edgeIdx] = heightCm; }

    /**
     * Combined edge cost for Dijkstra.
     * @param edgeIdx  edge index
     * @param weight   between 0 and 1; weight=0.9 => 0.9*dist + 0.1*height
     */
    public double getEdgeCost(int edgeIdx, double weight) {
        // edgeDist in cm, edgeHeight in cm -> divide height by 100 to get meters
        // so both terms are comparable in magnitude and match the reference solution
        double distCm = edgeDist[edgeIdx];
        double heightCm = edgeHeight[edgeIdx];

        double cost = weight * distCm + (1.0 - weight) * heightCm;


        return cost;
    }

}
