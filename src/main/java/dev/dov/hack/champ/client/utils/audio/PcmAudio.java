package dev.dov.hack.champ.client.utils.audio;

import java.nio.ShortBuffer;

record PcmAudio(ShortBuffer samples, int channels, int sampleRate) {
}
