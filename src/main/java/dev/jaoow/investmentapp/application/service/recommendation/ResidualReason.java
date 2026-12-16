package dev.jaoow.investmentapp.application.service.recommendation;

public enum ResidualReason {
    NO_ELIGIBLE_ASSETS("Nenhum ativo pode ser comprado: revise metas, habilitação, preço teto e cotações."),
    ABOVE_CEILING("Os ativos com meta estão acima do preço teto ou sem cotação válida."),
    NO_GAP_AVAILABLE("Sem candidatos com gap disponível: os ativos elegíveis atingiram a meta ou o limite da classe, "
            + "ou o gap restante não comporta uma unidade inteira."),
    INSUFFICIENT_FOR_UNIT("O aporte/saldo restante é insuficiente para comprar uma unidade inteira dos ativos com gap disponível.");

    private final String message;

    ResidualReason(String message) {
        this.message = message;
    }

    public String message() {
        return message;
    }
}
