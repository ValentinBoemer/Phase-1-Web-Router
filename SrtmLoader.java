import java.io.*;
import java.util.HashMap;
import java.util.Map;

/**
 * Loads NASA SRTM .hgt elevation files and assigns height data to graph edges.
 *
 * Each .hgt file (e.g. N47E008.hgt) covers a 1°x1° tile and contains
 * 3601x3601 big-endian signed 16-bit elevation samples in row-major order,
 * from north-west to south-east.
 *
 * Usage:
 *   SrtmLoader loader = new SrtmLoader("/path/to/srtm/folder");
 *   loader.assignHeights(graph);
 */
public class SrtmLoader {

    private static final int SAMPLES = 3601; // samples per axis per tile

    private final String srtmFolder;

    // Cache: tile key "N47E008" -> short[3601*3601] elevation grid
    private final Map<String, short[]> tileCache = new HashMap<>();

    public SrtmLoader(String srtmFolder) {
        this.srtmFolder = srtmFolder;
    }

    // -------------------------------------------------------------------------
    // Public API
    // -------------------------------------------------------------------------

    /**
     * For every edge in the graph, compute the absolute height difference
     * between source and target node (in centimetres) using bilinear
     * interpolation of SRTM data, and store it via graph.setEdgeHeight().
     */
    public int[] assignHeights(Graph graph) {
        int n = graph.getNodeCount();
        int m = graph.getEdgeCount();

        // Step 1: interpolate elevation (in cm) for every node
        int[] nodeHeightCm = new int[n];
        for (int v = 0; v < n; v++) {
            nodeHeightCm[v] = getElevationCm(graph.getLat(v), graph.getLon(v));
        }

        // Step 2: store |h(target) - h(source)| in cm
        for (int e = 0; e < m; e++) {
            int src = getEdgeSrc(graph, e);
            int trg = graph.getEdgeTrg(e);
            int diff = Math.abs(nodeHeightCm[trg] - nodeHeightCm[src]);
            graph.setEdgeHeight(e, diff);
        }

        System.out.printf("  SRTM heights assigned for %,d nodes, %,d edges%n", n, m);
        return nodeHeightCm;
    }

    // -------------------------------------------------------------------------
    // Elevation lookup with bilinear interpolation
    // -------------------------------------------------------------------------

    /**
     * Returns the interpolated elevation at (lat, lon) in centimetres.
     *
     * The four surrounding SRTM grid points A, B, C, D are:
     *
     *   B(latFloor+1, lonFloor)   D(latFloor+1, lonFloor+1)
     *            |                         |
     *     Δlat_u |          W              | Δlat_u
     *   U -------+--------- W -----+------ V
     *            |    Δlon_l   Δlon_u      |
     *     Δlat_l |                         | Δlat_l
     *   A(latFloor, lonFloor)     C(latFloor, lonFloor+1)
     *
     * h(U) = [h(A)*Δlat_u + h(B)*Δlat_l] / (Δlat_l + Δlat_u)
     * h(V) = [h(C)*Δlat_u + h(D)*Δlat_l] / (Δlat_l + Δlat_u)
     * h(W) = [h(U)*Δlon_u + h(V)*Δlon_l] / (Δlon_l + Δlon_u)
     */
    private int getElevationCm(double lat, double lon) {
        int latFloor = (int) Math.floor(lat);
        int lonFloor = (int) Math.floor(lon);




        short[] tile = getTile(latFloor, lonFloor);
        if (tile == null) return 0; // tile not available → treat as sea level

        // Fractional offsets within the tile (0..1)
        // SRTM row 0 = northern edge (latFloor+1), row 3600 = southern edge (latFloor)
        // SRTM col 0 = western edge  (lonFloor),   col 3600 = eastern edge  (lonFloor+1)
        double fracLat = lat - latFloor; // 0 = south edge, 1 = north edge
        double fracLon = lon - lonFloor; // 0 = west edge,  1 = east edge

        // Grid indices of the four surrounding samples
        // row index: row 0 is north (lat+1), so row = (1 - fracLat) * 3600
        double rowD = (1.0 - fracLat) * (SAMPLES - 1);
        double colD = fracLon         * (SAMPLES - 1);

        int rowLow = (int) rowD;   // row of the northern pair (B, D)
        int rowHigh = rowLow + 1;  // row of the southern pair (A, C)
        int colLow  = (int) colD;  // col of western pair (A, B)
        int colHigh = colLow  + 1; // col of eastern pair (C, D)

        // Clamp to valid range
        rowLow  = Math.min(rowLow,  SAMPLES - 1);
        rowHigh = Math.min(rowHigh, SAMPLES - 1);
        colLow  = Math.min(colLow,  SAMPLES - 1);
        colHigh = Math.min(colHigh, SAMPLES - 1);

        // Read heights of the 4 corner samples
        // Mapping to the slide's labels: A=SW, B=NW, C=SE, D=NE
        double hA = getSample(tile, rowHigh, colLow);   // SW (latFloor,   lonFloor)
        double hB = getSample(tile, rowLow,  colLow);   // NW (latFloor+1, lonFloor)
        double hC = getSample(tile, rowHigh, colHigh);  // SE (latFloor,   lonFloor+1)
        double hD = getSample(tile, rowLow,  colHigh);  // NE (latFloor+1, lonFloor+1)

        // Distances from W to grid lines (as fractions of one grid cell)
        double dLatU = rowD - rowLow;    // Δlat_u: distance to northern row
        double dLatL = 1.0 - dLatU;     // Δlat_l: distance to southern row
        double dLonU = colD - colLow;   // Δlon_u: distance to eastern col  (= Δlon_r)
        double dLonL = 1.0 - dLonU;    // Δlon_l: distance to western col

        // Bilinear interpolation following the slide's formulas:
        //   h(U) = [h(A)*Δlat_u + h(B)*Δlat_l] / (Δlat_l + Δlat_u)
        //   h(V) = [h(C)*Δlat_u + h(D)*Δlat_l] / (Δlat_l + Δlat_u)
        //   h(W) = [h(U)*Δlon_u + h(V)*Δlon_l] / (Δlon_l + Δlon_u)
        double dLatSum = dLatL + dLatU; // immer 1.0, außer am Kachelrand geklampt
        double dLonSum = dLonL + dLonU;

        // 1. Breitengrade: Zurück auf deinen Ursprung (der war korrekt zur Folie!)
        double hU = (dLatSum == 0) ? hA : (hA * dLatU + hB * dLatL) / dLatSum;
        double hV = (dLatSum == 0) ? hC : (hC * dLatU + hD * dLatL) / dLatSum;

        // 2. Längengrade KORREKTUR: hU (Westen) muss mit dem Abstand nach Osten (dLonL)
        // multipliziert werden, und hV (Osten) mit dem Abstand nach Westen (dLonU).
        double hW = (dLonSum == 0) ? hU : (hU * dLonL + hV * dLonU) / dLonSum;

        // Convert metres → centimetres
        return (int) Math.round(hW * 100.0);
    }

    // -------------------------------------------------------------------------
    // Tile loading (cached)
    // -------------------------------------------------------------------------

    /** Returns the tile for (latFloor, lonFloor), loading it on first access. */
    private short[] getTile(int latFloor, int lonFloor) {
        String key = tileKey(latFloor, lonFloor);
        if (tileCache.containsKey(key)) {
            return tileCache.get(key); // may be null if file was missing
        }

        short[] data = loadTile(latFloor, lonFloor);
        tileCache.put(key, data);     // cache even null (= "not found")
        return data;
    }

    /**
     * Reads a single .hgt file into a short[3601*3601] array.
     * Returns null if the file does not exist (e.g. ocean tiles).
     */
    private short[] loadTile(int latFloor, int lonFloor) {
        String filename = buildFilename(latFloor, lonFloor);
        File file = new File(srtmFolder, filename);
        if (!file.exists()) {
            // Try without directory prefix in case folder contains files directly
            System.out.println("  SRTM tile not found: " + file.getPath() + " (treating as 0m)");
            return null;
        }

        int totalSamples = SAMPLES * SAMPLES;
        short[] data = new short[totalSamples];

        try (DataInputStream dis = new DataInputStream(
                new BufferedInputStream(new FileInputStream(file), 1 << 16))) {
            for (int i = 0; i < totalSamples; i++) {
                data[i] = dis.readShort(); // big-endian signed 16-bit
            }
        } catch (IOException e) {
            System.out.println("  Error reading SRTM tile " + filename + ": " + e.getMessage());
            return null;
        }

        System.out.println("  Loaded SRTM tile: " + filename);
        return data;
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static short getSample(short[] tile, int row, int col) {
        short v = tile[row * SAMPLES + col];
        // SRTM uses -32768 as "no data" — treat as 0
        return (v == Short.MIN_VALUE) ? 0 : v;
    }

    private static String tileKey(int lat, int lon) {
        return buildFilename(lat, lon);
    }

    /** Builds the filename, e.g. N47E008.hgt or S34W058.hgt */
    private static String buildFilename(int lat, int lon) {
        char ns = (lat >= 0) ? 'N' : 'S';
        char ew = (lon >= 0) ? 'E' : 'W';
        int absLat = Math.abs(lat);
        int absLon = Math.abs(lon);
        return String.format("%c%02d%c%03d.hgt", ns, absLat, ew, absLon);
    }

    /**
     * Helper: recover the source node index for edge e.
     *
     * Graph.java stores the offset array but does not expose getEdgeSrc(e)
     * directly (edgeSrc is only used during construction).  We can find the
     * source by binary-searching the offset array using getEdgeStart/End, but
     * it is faster to rebuild a compact srcForEdge[] array once.
     *
     * This method is called once during assignHeights() to build that array
     * lazily (stored in the field below), then reused.
     */
    private int[] edgeSrcCache = null;

    private int getEdgeSrc(Graph graph, int edgeIdx) {
        if (edgeSrcCache == null) {
            edgeSrcCache = buildEdgeSrcArray(graph);
        }
        return edgeSrcCache[edgeIdx];
    }

    private static int[] buildEdgeSrcArray(Graph graph) {
        int n = graph.getNodeCount();
        int m = graph.getEdgeCount();
        int[] src = new int[m];
        for (int v = 0; v < n; v++) {
            for (int e = graph.getEdgeStart(v); e < graph.getEdgeEnd(v); e++) {
                src[e] = v;
            }
        }
        return src;
    }
}