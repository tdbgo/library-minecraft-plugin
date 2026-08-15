package com.playcity.library.storage;

import java.time.Instant;

/** A book owned by a library, independently of its optional physical lectern placement. */
public record LibraryHolding(String libraryName, String isbn, Instant acquiredAt) {
}
