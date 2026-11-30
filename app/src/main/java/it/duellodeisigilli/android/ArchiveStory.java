package it.duellodeisigilli.android;

import it.duellodeisigilli.engine.ArchiveGame;

enum ArchiveStory {
    CIRCLE(ArchiveGame.Game.CIRCLE, "Custodi del Cerchio", "Alquerque",
            "Dopo la tregua, le scuole affidano tre sigilli a un nuovo ordine. La prova del Cerchio decide chi li custodirà.",
            "Muovi un guardiano di una casella lungo una linea. Puoi saltare un rivale e catturarlo se la casella successiva è libera. Conserva gli stessi due sigilli fino al tuo turno successivo per vincere."),
    FORGES(ArchiveGame.Game.FORGES, "Le Fucine Gemelle", "Mulino",
            "Le maestre fabbre devono riforgiare la chiave della torre. Chi controlla le fucine potrà incidervi il proprio marchio.",
            "Posa uno dei tuoi cinque apprendisti o spostane uno lungo una linea. Allineane tre in orizzontale o verticale per conquistare una fucina sotto o accanto all’allineamento. Conservane due fino al tuo prossimo turno."),
    EXILE(ArchiveGame.Game.EXILE, "La Via dell’Esule", "Hnefatafl",
            "Un messaggero porta al consiglio il testo della tregua. I custodi della strada mettono alla prova il suo diritto di passaggio.",
            "Scorri in orizzontale o verticale. Una pedina presa tra due rivali viene catturata. Il messaggero deve raggiungere il varco aperto e viene preso se è circondato. Dopo ogni sua mossa cambia il varco aperto. Hai 12 turni di scorta, poi i ruoli si invertono. Vince la fuga più rapida."),
    EMBERS(ArchiveGame.Game.EMBERS, "Il Giardino delle Braci", "Mancala",
            "Il giardino della torre custodisce le ultime braci del torneo. Le scuole si sfidano a riaccendere i bracieri prima del tramonto.",
            "Scegli una coppa sulla tua riga. Distribuisci le sue braci una alla volta nel cerchio, in ordine crescente, tornando a 1 dopo l’8. Accendi un braciere se l’ultima brace lo porta alla quantità indicata. Vince chi accende due bracieri. Se un giocatore non può seminare, contano i bracieri accesi."),
    CLOISTER(ArchiveGame.Game.CLOISTER, "Le Ombre del Chiostro", "Fanorona",
            "Nel chiostro, tre lanterne proteggono il passaggio verso il consiglio. Per mantenerle accese occorre presidiare la luce.",
            "Muovi di una casella lungo una linea. Catturi una fila rivale se avanzi verso di essa o ti allontani lungo la stessa linea. Se puoi catturare in entrambi i modi, scegli quale. Conserva le stesse due lanterne fino al tuo turno successivo.");

    final ArchiveGame.Game game;
    final String title;
    final String inspiration;
    final String story;
    final String rules;

    ArchiveStory(ArchiveGame.Game game, String title, String inspiration, String story, String rules) {
        this.game = game;
        this.title = title;
        this.inspiration = inspiration;
        this.story = story;
        this.rules = rules;
    }
}
