package de.vigo.friendssmp.perk;

import java.util.Locale;

/** Rang-Faehigkeiten. Nuetzlich, aber nicht OP. */
public enum Ability {
    WERKBANK("werkbank", "Werkbank to go", "/werkbank", "Oeffnet ueberall eine Werkbank."),
    ENDERKISTE("enderkiste", "Enderkiste to go", "/ec", "Oeffnet ueberall deine Enderkiste."),
    NACHTSICHT("nachtsicht", "Nachtsicht", "/nachtsicht", "Schaltet Nachtsicht an/aus."),
    TODESPUNKT("todespunkt", "Todespunkt", "/todespunkt", "Zeigt, wo und wie weit weg du zuletzt gestorben bist."),
    CLAIMFLUG("claimflug", "Claim-Flug", "/claimflug", "Fliegen in eigenen und vertrauten Claims (nicht im Kampf)."),
    MUELL("muell", "Muelleimer", "/muell", "Oeffnet einen Muelleimer zum Wegwerfen von Items."),
    AMBOSS("amboss", "Amboss to go", "/amboss", "Oeffnet ueberall einen Amboss."),
    SCHLEIFSTEIN("schleifstein", "Schleifstein to go", "/schleifstein", "Oeffnet ueberall einen Schleifstein."),
    SCHMIEDE("schmiede", "Schmiede to go", "/schmiede", "Oeffnet ueberall einen Schmiedetisch (Netherite-Upgrade)."),
    STEINMETZ("steinmetz", "Steinmetz to go", "/steinmetz", "Oeffnet ueberall eine Steinsaege."),
    ZAUBERTISCH("zaubertisch", "Zaubertisch to go", "/zaubertisch", "Zaubertisch wie mit 15 Buecherregalen (bis Stufe 30)."),
    BRAUSTAND("braustand", "Eigener Braustand", "/braustand", "Dein persoenlicher Braustand, braut auch weiter, wenn du ihn schliesst."),
    HEILEN("heilen", "Kaiserliche Heilung", "/heilen", "Volle Herzen und Hunger, alle 15 Minuten, nicht im Kampf."),
    SPUR("spur", "Partikel-Spur", "/spur", "Funkelnde Spur hinter dir (rein optisch)."),
    HUT("hut", "Hut", "/hut", "Setzt das Item in deiner Hand als Hut auf."),
    FEUERWERK("feuerwerk", "Join-Feuerwerk", "automatisch", "Feuerwerk und Ansage, wenn du joinst.");

    private final String id;
    private final String label;
    private final String command;
    private final String description;

    Ability(String id, String label, String command, String description) {
        this.id = id;
        this.label = label;
        this.command = command;
        this.description = description;
    }

    public String id() {
        return id;
    }

    public String label() {
        return label;
    }

    public String command() {
        return command;
    }

    public String description() {
        return description;
    }

    public static Ability byId(String id) {
        if (id == null) {
            return null;
        }
        String key = id.trim().toLowerCase(Locale.ROOT);
        for (Ability a : values()) {
            if (a.id.equals(key) || a.name().equalsIgnoreCase(key)) {
                return a;
            }
        }
        return null;
    }
}
