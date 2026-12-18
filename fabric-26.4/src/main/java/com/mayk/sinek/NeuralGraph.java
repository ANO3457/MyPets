package com.mayk.sinek;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import net.fabricmc.loader.api.FabricLoader;

/** Read-only, memory-mapped MaleCNS v1.0 graph created by tools/build_neural_graph.py. */
public final class NeuralGraph {
    public static final int VISUAL_LEFT = 0;
    public static final int VISUAL_RIGHT = 1;
    public static final int OLFACTORY = 2;
    public static final int GUSTATORY = 3;
    public static final int FLIGHT_LEFT = 4;
    public static final int FLIGHT_RIGHT = 5;
    public static final int ESCAPE_LEFT = 6;
    public static final int ESCAPE_RIGHT = 7;

    private final ByteBuffer data;
    private final int neurons;
    private final int edges;
    private final int neurotransmitterStart;
    private final int offsetStart;
    private final int targetStart;
    private final int weightStart;
    private final int[][] channels;
    private final byte[] outputTags;

    private NeuralGraph(ByteBuffer data, int neurons, int edges, int neurotransmitterStart,
                        int offsetStart, int targetStart, int weightStart, int[][] channels) {
        this.data = data;
        this.neurons = neurons;
        this.edges = edges;
        this.neurotransmitterStart = neurotransmitterStart;
        this.offsetStart = offsetStart;
        this.targetStart = targetStart;
        this.weightStart = weightStart;
        this.channels = channels;
        this.outputTags = new byte[neurons];
        for (int channel = FLIGHT_LEFT; channel <= ESCAPE_RIGHT; channel++) {
            for (int neuron : channels[channel]) {
                outputTags[neuron] |= (byte) (1 << (channel - FLIGHT_LEFT));
            }
        }
    }

    public static NeuralGraph load() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("sinek/malecns-v1.bin");
        if (!Files.isRegularFile(path)) {
            Sinek.LOGGER.warn("MaleCNS graph not found at {}. Fly uses simple fallback AI.", path);
            return null;
        }
        try (FileChannel file = FileChannel.open(path, StandardOpenOption.READ)) {
            if (file.size() < 24 || file.size() > Integer.MAX_VALUE) {
                throw new IOException("Invalid graph file size: " + file.size());
            }
            ByteBuffer data = file.map(FileChannel.MapMode.READ_ONLY, 0, file.size())
                .order(ByteOrder.LITTLE_ENDIAN);
            byte[] magic = new byte[8];
            data.get(magic);
            if (!Arrays.equals(magic, new byte[] {'M', 'C', 'N', 'S', 'V', '1', 0, 0})) {
                throw new IOException("Invalid MaleCNS graph header");
            }
            int version = data.getInt();
            int neurons = data.getInt();
            int edges = data.getInt();
            int channelCount = data.getInt();
            if (version != 1 || neurons < 100_000 || neurons > 250_000 ||
                edges < 1_000_000 || channelCount != 8) {
                throw new IOException("Unexpected MaleCNS graph dimensions");
            }
            long ntStart = 24L + 8L * neurons;
            long offsetStart = ntStart + neurons;
            long targetStart = offsetStart + 4L * (neurons + 1L);
            long weightStart = targetStart + 4L * edges;
            long channelStart = weightStart + 4L * edges;
            if (channelStart > file.size()) {
                throw new IOException("Truncated MaleCNS graph");
            }
            data.position((int) channelStart);
            int[][] channels = new int[channelCount][];
            for (int channel = 0; channel < channelCount; channel++) {
                if (data.remaining() < 4) throw new IOException("Truncated channel table");
                int count = data.getInt();
                if (count < 0 || count > neurons || data.remaining() < count * 4L) {
                    throw new IOException("Invalid channel size");
                }
                channels[channel] = new int[count];
                for (int i = 0; i < count; i++) {
                    int index = data.getInt();
                    if (index < 0 || index >= neurons) throw new IOException("Invalid neuron index");
                    channels[channel][i] = index;
                }
            }
            if (data.getInt((int) offsetStart + neurons * 4) != edges) {
                throw new IOException("Graph edge offsets do not match edge count");
            }
            Sinek.LOGGER.info("Loaded MaleCNS v1.0 graph: {} neurons, {} edges", neurons, edges);
            return new NeuralGraph(data, neurons, edges, (int) ntStart,
                (int) offsetStart, (int) targetStart, (int) weightStart, channels);
        } catch (IOException | RuntimeException exception) {
            Sinek.LOGGER.error("Could not load MaleCNS graph", exception);
            return null;
        }
    }

    public int neuronCount() { return neurons; }
    public int edgeCount() { return edges; }
    public int[] channel(int channel) { return channels[channel]; }
    public int neurotransmitter(int neuron) { return Byte.toUnsignedInt(data.get(neurotransmitterStart + neuron)); }
    public int firstEdge(int neuron) { return data.getInt(offsetStart + neuron * 4); }
    public int lastEdge(int neuron) { return data.getInt(offsetStart + (neuron + 1) * 4); }
    public int target(int edge) { return data.getInt(targetStart + edge * 4); }
    public int weight(int edge) { return data.getInt(weightStart + edge * 4); }
    public int outputTag(int neuron) { return Byte.toUnsignedInt(outputTags[neuron]); }
}
