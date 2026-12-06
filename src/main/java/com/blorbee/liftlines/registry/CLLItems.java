package com.blorbee.liftlines.registry;

import com.blorbee.liftlines.content.cable.CableItem;
import com.tterrag.registrate.util.entry.ItemEntry;

import static com.blorbee.liftlines.CreateLiftLines.REGISTRATE;

public final class CLLItems {
    public static final ItemEntry<CableItem> IRON_CABLE =
        REGISTRATE.item("iron_cable", CableItem::new)
            .lang("Iron Cable")
            .register();

    public static final ItemEntry<CableItem> REINFORCED_CABLE =
        REGISTRATE.item("reinforced_cable", CableItem::new)
            .lang("Reinforced Cable")
            .register();

    public static void register() {}
}
