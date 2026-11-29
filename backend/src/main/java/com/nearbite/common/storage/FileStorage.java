package com.nearbite.common.storage;

import java.util.Optional;

public interface FileStorage {

    StoredImage storeImage(byte[] rawBytes);

    Optional<byte[]> loadImage(String filename);
}
