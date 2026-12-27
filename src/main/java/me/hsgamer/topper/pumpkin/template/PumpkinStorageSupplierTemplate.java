package me.hsgamer.topper.pumpkin.template;

import java.util.UUID;
import java.util.function.Function;

import me.hsgamer.topper.pumpkin.storage.PumpkinJsonFlatDataStorage;
import me.hsgamer.topper.storage.core.DataStorage;
import me.hsgamer.topper.storage.flat.converter.NumberFlatValueConverter;
import me.hsgamer.topper.storage.flat.converter.UUIDFlatValueConverter;

public class PumpkinStorageSupplierTemplate {
    private static final String DATA_FOLDER = "top";

    public Function<String, DataStorage<UUID, Double>> getNumberStorageSupplier() {
        return name -> new PumpkinJsonFlatDataStorage<>(
            DATA_FOLDER + "/" + name,
            new UUIDFlatValueConverter(),
            new NumberFlatValueConverter<>(Number::doubleValue)
        );
    }
}
