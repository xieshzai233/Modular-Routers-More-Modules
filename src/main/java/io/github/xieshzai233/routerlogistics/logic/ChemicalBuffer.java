package io.github.xieshzai233.routerlogistics.logic;

import java.util.Objects;
import java.util.function.Function;

import mekanism.api.chemical.ChemicalStack;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

/** One buffer per router. All mutation belongs to the logical server thread. */
public final class ChemicalBuffer {
    private ChemicalStack contents = ChemicalStack.EMPTY;
    private ChemicalStack quarantined = ChemicalStack.EMPTY;
    private String fault;
    private boolean activeTransfer;

    public ChemicalStack contents() { return contents.copy(); }
    public boolean isLocked() { return activeTransfer || fault != null; }
    public boolean canDetach() { return !isLocked() && contents.isEmpty() && quarantined.isEmpty(); }

    ChemicalTransfer.Result apply(Function<ChemicalStack, ChemicalTransfer.Result> operation,
                                  Runnable markDirty) {
        Objects.requireNonNull(operation);
        Objects.requireNonNull(markDirty);
        if (isLocked()) return new ChemicalTransfer.Result(contents(), 0, null);
        activeTransfer = true;
        try {
            ChemicalTransfer.Result result = operation.apply(contents());
            if (result.transferred() > 0 || result.fault() != null) {
                contents = result.buffer().copy();
                if (result.fault() != null) {
                    fault = result.fault().message();
                    quarantined = result.fault().recovered().copy();
                }
                markDirty.run();
            }
            return result;
        } finally {
            activeTransfer = false;
        }
    }

    public CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = unreadable.copy();
        if (!contents.isEmpty()) tag.put("contents", contents.save(registries));
        if (!quarantined.isEmpty()) tag.put("quarantine", quarantined.save(registries));
        if (fault != null) tag.putString("fault", fault);
        return tag;
    }

    public static ChemicalBuffer load(HolderLookup.Provider registries, CompoundTag tag) {
        ChemicalBuffer result = new ChemicalBuffer();
        result.fault = tag.contains("fault") ? tag.getString("fault") : null;
        if (isLegacyProbeFault(result.fault) && !tag.contains("quarantine")) result.fault = null;
        result.contents = readStack(registries, tag, "contents", result);
        result.quarantined = readStack(registries, tag, "quarantine", result);
        if (result.fault == null && (!result.quarantined.isEmpty() || result.contents.isRadioactive())) {
            result.fault = "Unexpected chemical in persisted buffer";
        }
        return result;
    }

    static boolean isLegacyProbeFault(String message) {
        return message != null && switch (message) {
            case "Source tank lookup failed", "Source extraction simulation failed", "Destination simulation failed",
                 "Invalid simulated insertion remainder" -> true;
            default -> false;
        };
    }

    private CompoundTag unreadable = new CompoundTag();

    private static ChemicalStack readStack(HolderLookup.Provider registries, CompoundTag tag, String key,
                                           ChemicalBuffer result) {
        var raw = tag.get(key);
        if (raw == null) return ChemicalStack.EMPTY;
        return ChemicalStack.parse(registries, raw).orElseGet(() -> {
            result.fault = "Unreadable chemical data: " + key;
            result.unreadable.put(key, raw.copy());
            return ChemicalStack.EMPTY;
        });
    }
}
