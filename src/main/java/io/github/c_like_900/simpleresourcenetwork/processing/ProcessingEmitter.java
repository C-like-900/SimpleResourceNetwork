package io.github.c_like_900.simpleresourcenetwork.processing;

import java.util.UUID;

/** The physical provider owns its short redstone pulse and the identity used by server-side interactions. */
public interface ProcessingEmitter {
    void pulseForProcessing();

    default int processingPulseDuration() {
        return 4;
    }

    UUID processingOwner();
}
