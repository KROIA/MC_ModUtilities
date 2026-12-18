package net.kroia.modutilities.networking.multi_server.codec;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.ByteToMessageDecoder;
import io.netty.handler.codec.DecoderException;
import net.kroia.modutilities.networking.ExtraCodecUtils;
import net.kroia.modutilities.networking.multi_server.payload.*;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
//import net.minecraft.resources.ResourceLocation; // mc<=1.21.10
import net.minecraft.resources.Identifier; // mc>=1.21.11

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Converts raw bytes received over TCP back into {@link Payload} objects.
 *
 * This decoder runs AFTER {@code LengthFieldBasedFrameDecoder}, which means
 * by the time this runs the {@code ByteBuf} already contains exactly one
 * complete frame — no need to worry about partial reads.
 */
public class PayloadDecoder extends ByteToMessageDecoder {

    /**
     * Decodes a single framed message into a {@link Payload} and adds it to {@code out}.
     * <p>
     * The first byte of the frame is interpreted as the packet ID and used to
     * select the correct {@link Payload} subtype to construct.
     *
     * @param ctx The Netty channel handler context for this connection.
     * @param in  The byte buffer holding exactly one complete frame to decode.
     * @param out The list to which the decoded {@link Payload} is appended for
     *            the next handler in the pipeline.
     *
     * @throws DecoderException If the leading packet ID byte does not correspond
     *                          to any known {@link Payload} subtype.
     *
     * @apiNote
     * Runs on the Netty I/O thread. Returns immediately if the buffer is empty.
     */
    @Override
    protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) {
        if (!in.isReadable()) return;

        int packetId = in.readByte() & 0xFF;

        Payload payload = switch (packetId)
        {
            case PacketIds.HANDSHAKE -> readHandshake(in);
            case PacketIds.HANDSHAKE_RESULT ->  HandshakeResultPayload.STREAM_CODEC.decode(in);
            case PacketIds.BROADCAST -> new BroadcastPayload(
                    readString(in),  // senderName
                    readString(in),  // fromServer
                    readString(in)   // message
            );
            case PacketIds.MANUAL_DISCONNECT ->  ManualDisconnectionPayload.STREAM_CODEC.decode(in);
            case PacketIds.FORWARD_PACKET -> new ForwardPacketPayload(
                    ExtraCodecUtils.nullable(UUIDUtil.STREAM_CODEC).decode(in),
                    //ResourceLocation.STREAM_CODEC.decode(in), // mc<=1.21.10
                    Identifier.STREAM_CODEC.decode(in), // mc>=1.21.11
                    ByteBufCodecs.BYTE_ARRAY.decode(in)
            );
            default -> throw new DecoderException(
                    "Unknown hub packet ID: 0x" + Integer.toHexString(packetId));
        };

        // One frame = one payload: drop fields appended by newer peers instead of decoding them as the next packet.
        in.skipBytes(in.readableBytes());
        out.add(payload); // passes decoded object to the next pipeline handler
    }

    private HandshakePayload readHandshake(ByteBuf in) {
        String serverId = readString(in);
        String token = readString(in);
        String mcVersion = in.isReadable() ? readString(in) : ""; // absent from older slaves
        java.util.UUID uid = in.isReadable() ? UUIDUtil.STREAM_CODEC.decode(in) : null; // absent from older slaves
        if (uid != null && uid.getMostSignificantBits() == 0L && uid.getLeastSignificantBits() == 0L)
            uid = null; // nil uuid = placeholder, see PayloadEncoder
        java.util.Map<String, String> modVersions = new java.util.HashMap<>();
        if (in.isReadable())
            for (int i = in.readShort() & 0xFFFF; i > 0; i--)
                modVersions.put(readString(in), readString(in));
        return new HandshakePayload(serverId, token, mcVersion, uid, java.util.Map.copyOf(modVersions));
    }

    /**
     * Reads a UTF-8 string written by {@link PayloadEncoder#writeString}.
     */
    private String readString(ByteBuf buf) {
        int length = buf.readShort() & 0xFFFF;
        byte[] bytes = new byte[length];
        buf.readBytes(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }
}