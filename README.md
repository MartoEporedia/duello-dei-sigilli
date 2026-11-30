# Duello dei Sigilli

Prototipo Android nativo di un duello tattico per due maghi. Ambra e Giada si sfidano su una plancia 9×9. Nella modalità classica vince chi raggiunge una qualsiasi casella della riga sul lato opposto. A ogni turno puoi avanzare oppure evocare un muro di rune, purché entrambi i maghi abbiano ancora almeno una via verso la propria riga di arrivo.

L’app include una modalità contro il bot e una per due persone sullo stesso telefono. Funziona offline e salva una partita in corso. Puoi scegliere i nomi dal menu **Personalizza nomi**. Nel menu **Regole** trovi i dettagli su salti, aggiramenti e piazzamento dei muri.

## Torneo delle Due Scuole

Le quattro prove raccontano la rivalità tra due scuole di magia. In singolo ci sono tre percorsi indipendenti, **Facile**, **Medio** e **Difficile**. Si parte dalla Classica e si sblocca la prova successiva dello stesso percorso vincendo. I progressi si salvano sul dispositivo. In due sullo stesso telefono sono disponibili tutte le prove da subito.

- **Classica**. Attraversa l’arena e raggiungi la riga opposta.
- **Caccia alle Rune**. Raccogli tre delle cinque rune sparse nell’archivio.
- **Duello delle Porte**. Aziona le leve per aprire o chiudere i passaggi verso la riga opposta.
- **Assedio alla Torre**. Raggiungi la torre in E5 entro sedici turni, poi inverti i ruoli. Chi difende dispone di tre muri. Vince chi raggiunge la torre in meno turni.

## Altri giochi

Il menu **Altri giochi** raccoglie cinque giochi autonomi ambientati dopo la tregua delle Due Scuole. Ognuno ha regole proprie, una partita salvata separatamente e due modalità di gioco, contro il bot o in coppia sullo stesso telefono.

- **Custodi del Cerchio**, ispirato all’Alquerque. Cattura saltando e presidia due sigilli.
- **Le Fucine Gemelle**, ispirato al Mulino. Allinea tre apprendisti per controllare le fucine.
- **La Via dell’Esule**, ispirato all’Hnefatafl. Scorta il messaggero attraverso i varchi e inverti i ruoli.
- **Il Giardino delle Braci**, ispirato al Mancala. Distribuisci le braci e raggiungi le soglie dei bracieri.
- **Le Ombre del Chiostro**, ispirato al Fanorona. Cattura avanzando o arretrando e presidia due lanterne.

## Compilazione Android

Apri questa cartella in Android Studio con JDK 17 o 21, Android SDK 35 e Build Tools 35.0.0. Puoi eseguire la configurazione `app` su un emulatore o un dispositivo con Android 6.0 o successivo. Per compilare da terminale su Linux o macOS:

```sh
./gradlew :engine:test :app:assembleDebug :app:lintDebug
```

Su Windows usa `gradlew.bat`. Gradle salva l’APK in `app/build/outputs/apk/debug/app-debug.apk`.

## Release automatiche

Al merge di una pull request su `main`, GitHub Actions esegue i test del motore e il lint Android, poi compila e pubblica l’APK del commit unito. Il tag include la versione dell’app e il numero della build, ad esempio `v0.2.2-build.1`. Gli APK sono disponibili nelle [release di GitHub](https://github.com/MartoEporedia/duello-dei-sigilli/releases).

L’APK usa la firma di debug del runner. Se Android rileva una firma diversa da quella della copia installata, può essere necessaria una nuova installazione.

## Base per il porting iOS

`engine` contiene lo stato della partita, la verifica delle mosse e il bot in Java senza dipendenze Android. `app` contiene l’interfaccia nativa e il salvataggio locale. Per un porting a Swift, il modulo `engine` è il riferimento per replicare regole, selezione delle mosse del bot e comportamento del salvataggio senza dipendere dalle viste Android.

## Licenza

Il progetto è distribuito con licenza [Apache 2.0](LICENSE).
