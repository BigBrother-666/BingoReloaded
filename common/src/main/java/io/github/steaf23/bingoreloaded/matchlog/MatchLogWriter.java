package io.github.steaf23.bingoreloaded.matchlog;

import java.io.IOException;

interface MatchLogWriter {
    void append(String text) throws IOException;
    void discard() throws IOException;
}
