package io.github.steaf23.bingoreloaded.data.world;

import java.io.IOException;
import java.util.function.Supplier;

@FunctionalInterface
public interface WorldResetter {
    /**
     * Replace an empty group on the server thread using its original creation settings.
     * An IOException means the old group is intact and the operation can be retried.
     * If recovery fails, throw an IllegalStateException to keep the session closed.
     */
    WorldGroup reset(WorldGroup original, Supplier<WorldGroup> create) throws IOException;
}
