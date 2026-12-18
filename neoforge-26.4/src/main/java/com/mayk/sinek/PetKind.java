package com.mayk.sinek;

public enum PetKind {
    FARMER("farmer", 0x7DA943, 0xE7C36A),
    WOODCUTTER("woodcutter", 0x785333, 0x5FA948),
    MINER("miner", 0x687685, 0x66D4DF),
    CARETAKER("caretaker", 0xDED0AD, 0xAF824A),
    COURIER("courier", 0x697EA1, 0xA67A44),
    ALCHEMIST("alchemist", 0x5E367F, 0x6CDF47),
    LOADER("chunk_keeper", 0x556C95, 0x8CEBE0),
    ENERGY("energy_pet", 0x393C43, 0xE19147),
    BUILDER("builder", 0xF1C349, 0x4E7185),
    COPIER("copier", 0x284765, 0x58D7DB);

    public final String id;
    public final int primaryColor;
    public final int secondaryColor;

    PetKind(String id, int primaryColor, int secondaryColor) {
        this.id = id;
        this.primaryColor = primaryColor;
        this.secondaryColor = secondaryColor;
    }

    public String translationKey() {
        return "entity.pet." + id;
    }

    public boolean constructor() {return this==BUILDER || this==COPIER;}

    public boolean requiresWorkArea() {
        return this != COURIER && this != ALCHEMIST && this != LOADER && this != ENERGY;
    }
}
