package io.github.mrjallas.cecvolume;
enum Result {
    OFF("Início automático desligado. O volume atual continua funcionando."),
    PENDING("Aguardando a inicialização da TCL."),
    ALREADY("A versão 10 já estava em execução."),
    STARTED("A versão 10 iniciou e vai aguardar o Sony e o controle."),
    REQUESTED("Pedido enviado. Confira se o visor do Sony mostra TV e se o som voltou."),
    BUILD("Esta versão exige a TCL G15 com o software V048."),
    FILE("O arquivo da versão 10 está ausente ou diferente. Nenhum arquivo existente foi substituído."),
    STOP("A ponte foi parada. Use o comando start no computador para reativá-la."),
    SETTING("O controle de áudio HDMI está desligado. A configuração foi preservada."),
    WAIT("A TV ainda não confirmou a execução. Tente outra vez quando terminar de ligar."),
    PORT("A depuração local não respondeu. Confira a opção de depuração na TCL e tente novamente."),
    AUTH("Falta autorização. Confira a identificação e confirme o pedido na TV ao ativar."),
    KEY("O Android não disponibilizou a chave exclusiva deste aplicativo."),
    SCHEDULE("A TCL não permitiu agendar o início. Verifique se o app está restrito em segundo plano.");
    final String text;
    Result(String text){this.text=text;}
    boolean ok(){return this==ALREADY || this==STARTED;}
    boolean retry(int attempts){return attempts<5 && (this==PORT||this==WAIT);}
    static Result returnResponse(String s){
        for(Result r:new Result[]{REQUESTED,BUILD,FILE,STOP,WAIT})
            if(s.trim().equals("SONY3_"+r.name()))return r;
        return WAIT;
    }
    static Result response(String s){
        for(Result r:new Result[]{ALREADY,STARTED,BUILD,FILE,STOP,SETTING,WAIT})
            if(s.trim().equals("SONY3_"+r.name()))return r;
        return WAIT;
    }
}
