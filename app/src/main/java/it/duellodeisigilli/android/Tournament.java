package it.duellodeisigilli.android;

import it.duellodeisigilli.engine.Duel;

enum Tournament {
    CLASSIC(Duel.Mode.CLASSIC, "Classica", "La sfida delle scuole",
            "La tregua tra le due scuole si rinnova nell’arena. Supera la linea rivale per ottenere l’accesso all’archivio.",
            "Raggiungi una qualsiasi casella della riga opposta. I muri devono lasciare a entrambi una via verso il traguardo.",
            "Il cancello dell’archivio si apre. Dietro la soglia brillano cinque rune."),
    RUNES(Duel.Mode.RUNES, "Caccia alle Rune", "L’archivio disperso",
            "Qualcuno ha spezzato la chiave della torre. I cinque frammenti sono nascosti tra le sale dell’archivio.",
            "Entra in una casella con una runa per raccoglierla. Vince chi arriva a tre. I muri devono lasciare raggiungibili tutte le rune rimaste.",
            "I frammenti si ricompongono in una mappa. Segna due leve sotto la torre."),
    GATES(Duel.Mode.GATES, "Duello delle Porte", "Il passaggio sommerso",
            "La mappa conduce a due porte runiche. Le leve possono aprire una via alla tua scuola o a quella rivale.",
            "Raggiungi la riga opposta. Quando sei su una leva puoi azionarla al posto di avanzare o evocare un muro. Entrambi devono conservare una via al traguardo.",
            "Oltre le porte, l’ultimo sigillo pulsa nel cuore della torre."),
    SIEGE(Duel.Mode.SIEGE, "Assedio alla Torre", "Il sigillo della tregua",
            "Le due scuole si sfidano per il diritto di riaccendere il sigillo. Ciascuna dovrà attaccare la torre e poi difenderla.",
            "Raggiungi il sigillo centrale entro 12 turni da attaccante. Solo chi difende può evocare muri. La plancia si ripristina quando i ruoli si invertono. Vince chi arriva in meno turni.",
            "Il sigillo della tregua si riaccende. Le due scuole mettono fine al torneo.");

    final Duel.Mode mode;
    final String title;
    final String chapter;
    final String story;
    final String rule;
    final String ending;

    Tournament(Duel.Mode mode, String title, String chapter, String story, String rule, String ending) {
        this.mode = mode;
        this.title = title;
        this.chapter = chapter;
        this.story = story;
        this.rule = rule;
        this.ending = ending;
    }

    static Tournament forMode(Duel.Mode mode) {
        switch (mode) {
            case RUNES: return RUNES;
            case GATES: return GATES;
            case SIEGE: return SIEGE;
            default: return CLASSIC;
        }
    }

    Tournament next() {
        return this == SIEGE ? null : values()[ordinal() + 1];
    }
}
