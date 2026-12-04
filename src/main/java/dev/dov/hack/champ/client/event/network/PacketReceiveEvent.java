package dev.dov.hack.champ.client.event.network;

import dev.dov.hack.champ.client.event.Event;
import net.minecraft.network.packet.Packet;

public class PacketReceiveEvent extends Event {
    private Packet<?> packet;

    
    public PacketReceiveEvent(Packet<?> packet) {
        this.packet = packet;
    }

    
    public Packet<?> getPacket() {
        return packet;
    }
}
