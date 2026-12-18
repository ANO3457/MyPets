package com.mayk.sinek;

public enum ChestRole {
    FARMER("ciftci_sandigi", "Çiftçi"),
    WOODCUTTER("oduncu_sandigi", "Oduncu"),
    MINER("madenci_sandigi", "Madenci"),
    CARETAKER("bakici_sandigi", "Bakıcı"),
    ALCHEMIST("simya_sandigi", "Simya malzemesi"),
    ALCHEMIST_OUTPUT("simya_ciktisi", "Simya çıktısı"),
    COURIER("ana_depo", "Ana depo"),
    FOOD("yemek_sepeti", "Yemek sepeti"),
    BUILDER("insaatci_sandigi", "İnşaatçı malzemesi"),
    COPIER("kopyaci_sandigi", "Kopyacı malzemesi");

    public final String id;
    public final String title;

    ChestRole(String id, String title) {
        this.id = id;
        this.title = title;
    }

    public static ChestRole forPet(PetKind kind) {
        return switch (kind) {
            case BUILDER -> BUILDER;
            case COPIER -> COPIER;
            case FARMER -> FARMER;
            case WOODCUTTER -> WOODCUTTER;
            case MINER -> MINER;
            case CARETAKER -> CARETAKER;
            case ALCHEMIST -> ALCHEMIST;
            case COURIER -> COURIER;
            case LOADER, ENERGY -> null;
        };
    }

    public static ChestRole fromId(String id) {
        for (ChestRole role : values()) if (role.id.equals(id)) return role;
        return null;
    }
}
