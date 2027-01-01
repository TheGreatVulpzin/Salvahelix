package salvahelix;

import java.util.*;

/** Os nomes dos sons do MIDI: os 128 instrumentos e as pecas da bateria. */
final class Sounds {
    private static final String[] PT = ("Piano acústico,Piano brilhante,Piano elétrico de cauda,Piano de boteco,Piano elétrico 1,Piano elétrico 2,Cravo,Clavinete,"
        + "Celesta,Glockenspiel,Caixinha de música,Vibrafone,Marimba,Xilofone,Sinos tubulares,Saltério,"
        + "Órgão Hammond,Órgão percussivo,Órgão de rock,Órgão de igreja,Harmônio,Acordeão,Gaita,Bandoneon,"
        + "Violão de náilon,Violão de aço,Guitarra de jazz,Guitarra limpa,Guitarra abafada,Guitarra saturada,Guitarra distorcida,Harmônico de guitarra,"
        + "Baixo acústico,Baixo com dedo,Baixo com palheta,Baixo sem trastes,Baixo slap 1,Baixo slap 2,Baixo sintético 1,Baixo sintético 2,"
        + "Violino,Viola,Violoncelo,Contrabaixo,Cordas em trêmulo,Cordas em pizzicato,Harpa,Tímpanos,"
        + "Cordas 1,Cordas 2,Cordas sintéticas 1,Cordas sintéticas 2,Coro em Ah,Vozes em Uh,Voz sintética,Golpe de orquestra,"
        + "Trompete,Trombone,Tuba,Trompete com surdina,Trompa,Metais,Metais sintéticos 1,Metais sintéticos 2,"
        + "Sax soprano,Sax alto,Sax tenor,Sax barítono,Oboé,Corne inglês,Fagote,Clarinete,"
        + "Flautim,Flauta,Flauta doce,Flauta de Pã,Sopro de garrafa,Shakuhachi,Assobio,Ocarina,"
        + "Solo quadrado,Solo dente de serra,Solo calliope,Solo chiff,Solo charango,Solo voz,Solo quintas,Solo com baixo,"
        + "Fundo new age,Fundo quente,Fundo polysynth,Fundo coral,Fundo arco,Fundo metálico,Fundo halo,Fundo varredura,"
        + "Efeito chuva,Efeito trilha,Efeito cristal,Efeito atmosfera,Efeito brilho,Efeito duendes,Efeito ecos,Efeito ficção,"
        + "Cítara,Banjo,Shamisen,Koto,Kalimba,Gaita de foles,Rabeca,Shanai,"
        + "Sininho,Agogô,Tambor de aço,Bloco de madeira,Taiko,Tom melódico,Tambor sintético,Prato invertido,"
        + "Ruído de traste,Respiração,Ondas do mar,Passarinho,Telefone,Helicóptero,Aplausos,Tiro").split(",");
    private static final String[] EN = ("Acoustic grand piano,Bright piano,Electric grand piano,Honky-tonk piano,Electric piano 1,Electric piano 2,Harpsichord,Clavinet,"
        + "Celesta,Glockenspiel,Music box,Vibraphone,Marimba,Xylophone,Tubular bells,Dulcimer,"
        + "Drawbar organ,Percussive organ,Rock organ,Church organ,Reed organ,Accordion,Harmonica,Bandoneon,"
        + "Nylon guitar,Steel guitar,Jazz guitar,Clean guitar,Muted guitar,Overdriven guitar,Distortion guitar,Guitar harmonics,"
        + "Acoustic bass,Finger bass,Pick bass,Fretless bass,Slap bass 1,Slap bass 2,Synth bass 1,Synth bass 2,"
        + "Violin,Viola,Cello,Contrabass,Tremolo strings,Pizzicato strings,Harp,Timpani,"
        + "Strings 1,Strings 2,Synth strings 1,Synth strings 2,Choir aahs,Voice oohs,Synth voice,Orchestra hit,"
        + "Trumpet,Trombone,Tuba,Muted trumpet,French horn,Brass section,Synth brass 1,Synth brass 2,"
        + "Soprano sax,Alto sax,Tenor sax,Baritone sax,Oboe,English horn,Bassoon,Clarinet,"
        + "Piccolo,Flute,Recorder,Pan flute,Blown bottle,Shakuhachi,Whistle,Ocarina,"
        + "Square lead,Sawtooth lead,Calliope lead,Chiff lead,Charang lead,Voice lead,Fifths lead,Bass and lead,"
        + "New age pad,Warm pad,Polysynth pad,Choir pad,Bowed pad,Metallic pad,Halo pad,Sweep pad,"
        + "Rain effect,Soundtrack effect,Crystal effect,Atmosphere effect,Brightness effect,Goblins effect,Echoes effect,Sci-fi effect,"
        + "Sitar,Banjo,Shamisen,Koto,Kalimba,Bagpipe,Fiddle,Shanai,"
        + "Tinkle bell,Agogo,Steel drums,Woodblock,Taiko drum,Melodic tom,Synth drum,Reverse cymbal,"
        + "Fret noise,Breath noise,Seashore,Bird tweet,Telephone,Helicopter,Applause,Gunshot").split(",");
    static final int FIRST = 35, LAST = 81;
    private static final String[] DPT = ("Bumbo 2,Bumbo,Aro da caixa,Caixa,Palmas,Caixa eletrônica,Surdo grave,Chimbal fechado,Surdo agudo,Chimbal com pé,Tom grave,Chimbal aberto,Tom médio grave,"
        + "Tom médio agudo,Prato de ataque,Tom agudo,Prato de condução,Prato chinês,Cúpula do prato,Pandeiro,Prato splash,Cowbell,Prato de ataque 2,Vibraslap,Prato de condução 2,"
        + "Bongô agudo,Bongô grave,Conga abafada,Conga aberta,Conga grave,Timbale agudo,Timbale grave,Agogô agudo,Agogô grave,Cabaça,Maracas,Apito curto,Apito longo,Reco-reco curto,Reco-reco longo,"
        + "Claves,Bloco agudo,Bloco grave,Cuíca abafada,Cuíca aberta,Triângulo abafado,Triângulo aberto").split(",");
    private static final String[] DEN = ("Bass drum 2,Bass drum,Side stick,Snare,Hand clap,Electric snare,Low floor tom,Closed hi-hat,High floor tom,Pedal hi-hat,Low tom,Open hi-hat,Low-mid tom,"
        + "High-mid tom,Crash cymbal,High tom,Ride cymbal,Chinese cymbal,Ride bell,Tambourine,Splash cymbal,Cowbell,Crash cymbal 2,Vibraslap,Ride cymbal 2,"
        + "High bongo,Low bongo,Muted conga,Open conga,Low conga,High timbale,Low timbale,High agogo,Low agogo,Cabasa,Maracas,Short whistle,Long whistle,Short guiro,Long guiro,"
        + "Claves,High woodblock,Low woodblock,Muted cuica,Open cuica,Muted triangle,Open triangle").split(",");

    static String[] names() { return Lang.pt ? PT : EN; }
    static String name(int program) { return names()[Math.max(0, Math.min(127, program))]; }
    static String[] drums() { return Lang.pt ? DPT : DEN; }
    static String drum(int pitch) { return pitch < FIRST || pitch > LAST ? (Lang.pt ? "Nota " : "Note ") + pitch : drums()[pitch - FIRST]; }
    static String name(int program, boolean pt) { return (pt ? PT : EN)[Math.max(0, Math.min(127, program))]; }
    static String drum(int pitch, boolean pt) { return pitch < FIRST || pitch > LAST ? (pt ? "Nota " : "Note ") + pitch : (pt ? DPT : DEN)[pitch - FIRST]; }
    static String kit() { return Lang.pt ? "Bateria" : "Drums"; }
}
