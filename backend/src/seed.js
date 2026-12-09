// Frases iniciais, usadas só quando o banco está vazio. Novas frases entram pela página /admin.
const group = (category, period, text) =>
  text.trim().split('\n').map((line) => ({ category, period, text: line.trim() }));

export const SEED = [
  ...group('BOM_DIA', 'MORNING', `
    Bom dia! Que o seu café venha com calma e o seu dia com boas notícias.
    Bom dia! Hoje é uma página em branco: escreva a primeira linha com carinho.
    Que a sua manhã comece leve e siga leve.
    Bom dia! Respire fundo antes de olhar o celular de novo.
    O sol voltou. Você também pode recomeçar.
    Bom dia! Escolha uma coisa importante e comece por ela.
    Que hoje você encontre motivos pequenos para sorrir.
    Bom dia! Sem pressa: o dia é longo o suficiente para o que importa.
    Acorde seus planos junto com você.
    Bom dia! Um gesto gentil logo cedo muda o resto do dia.
    Hoje pode ser melhor que ontem, nem que seja um pouquinho.
    Bom dia! Beba água, abra a janela e vá em frente.
    Que a coragem acorde antes das preocupações.
    Bom dia! Você não precisa resolver a vida inteira hoje.
    Comece o dia sendo gentil com a pessoa no espelho.
  `),
  ...group('MOTIVACAO', 'ANY', `
    Comece pequeno, mas comece hoje.
    A coragem cresce a cada passo que você dá com medo mesmo.
    Feito com calma vale mais que perfeito e nunca entregue.
    Você não precisa ver a escada inteira para subir o primeiro degrau.
    Constância vence a pressa quase sempre.
    O primeiro passo não precisa ser bonito, só precisa existir.
    Quem tenta de novo já saiu na frente de quem desistiu.
    Seu ritmo também chega lá.
    Dez minutos de esforço valem mais que um dia de intenção.
    Errar mostra que você está se movendo.
    O que parece distante fica perto quando vira rotina.
    Você já superou dias que achou que não superaria.
    Não espere a vontade chegar: ela costuma aparecer no meio do caminho.
    Um pouco melhor a cada dia vira muito em um ano.
    Termine uma coisa antes de abraçar outras três.
    Pedir ajuda também é um jeito de avançar.
  `),
  ...group('REFLEXAO', 'ANY', `
    Nem todo dia rende muito, e tudo bem continuar devagar.
    O que você repete todos os dias diz mais que o que promete.
    Descansar também faz parte do caminho.
    Compare-se com quem você era ontem.
    Ouvir com atenção é um presente raro.
    Algumas respostas só chegam quando a gente para de procurar com pressa.
    Dizer não para o que pesa é dizer sim para o que importa.
    O tempo que você dá a alguém não volta, por isso vale tanto.
    Nem tudo que é urgente é importante.
    Mudar de ideia pode ser sinal de que você aprendeu algo.
    A vida acontece também nos intervalos.
    Você não controla o vento, mas pode ajeitar a vela.
    Há força em reconhecer que hoje não foi fácil.
    Aquilo que você cultiva é o que cresce.
    Uma conversa honesta evita muitas noites mal dormidas.
    Simplificar também é uma conquista.
  `),
  ...group('GRATIDAO', 'ANY', `
    Repare no que já deu certo antes de contar o que falta.
    Há alguém que torce por você, mesmo em silêncio.
    Um café quente e um minuto de paz já são um presente.
    Agradeça o dia comum: ele é a maior parte da vida.
    Lembre de quem te ajudou a chegar até aqui.
    O que hoje é rotina um dia foi desejo.
    Um muito obrigado dito na hora certa aquece duas pessoas.
    Seu corpo trabalha por você o dia inteiro. Cuide dele.
    Tem beleza no caminho que você faz sempre.
    Agradeça também pelas lições que não vieram do jeito que você queria.
    Uma boa risada é um luxo que não custa nada.
    Guarde na memória uma coisa boa de hoje.
    Ter com quem contar é uma riqueza.
    O ar fresco, a sombra, a água: o essencial costuma ser silencioso.
  `),
  ...group('PROVERBIO', 'ANY', `
    Água mole em pedra dura, tanto bate até que fura.
    De grão em grão, a galinha enche o papo.
    Quem não arrisca não petisca.
    Depois da tempestade vem a bonança.
    Devagar se vai ao longe.
    Quem espera sempre alcança.
    Mais vale um pássaro na mão do que dois voando.
    Cada macaco no seu galho.
    A união faz a força.
    Quem semeia vento colhe tempestade.
    Em boca fechada não entra mosquito.
    A pressa é inimiga da perfeição.
    Nada como um dia depois do outro.
    Quem tem boca vai a Roma.
    Casa de ferreiro, espeto de pau.
  `),
  ...group('BOA_NOITE', 'NIGHT', `
    Boa noite! O que ficou por fazer pode esperar até amanhã.
    Você fez o que deu para fazer hoje. Descanse.
    Boa noite! Deixe as preocupações do lado de fora do quarto.
    Que o seu sono seja tranquilo e o seu despertar, leve.
    Antes de dormir, lembre de uma coisa boa que aconteceu.
    Boa noite! Amanhã vem com tentativas novas.
    Desligue a tela um pouco mais cedo: o seu descanso merece.
    O dia acabou. Solte os ombros e respire.
    Boa noite! Perdoe-se pelo que não saiu como você queria.
    Silêncio também recarrega.
    Que a noite arrume o que o dia bagunçou.
    Boa noite! Quem descansa bem enxerga melhor.
    Feche o dia com gentileza, inclusive com você.
    Os problemas costumam parecer menores depois de uma boa noite.
  `),
  ...group('FOCO', 'ANY', `
    Escolha a tarefa mais importante e dê a ela a sua melhor hora.
    Feche as abas que não ajudam no que você está fazendo agora.
    Uma coisa de cada vez rende mais que cinco pela metade.
    Vinte e cinco minutos sem interrupção fazem diferença.
    Anote a distração para depois e volte ao que importa.
    Reunião boa termina com um próximo passo claro.
    Comece pelo que você está adiando.
    Pausas curtas mantêm a cabeça afiada.
    Clareza antes de velocidade.
    Entregue uma versão simples e melhore depois.
    O celular longe da mesa devolve horas à sua semana.
    Ao terminar o dia, deixe anotado por onde começar amanhã.
  `),
  ...group('AUTOESTIMA', 'ANY', `
    Você merece o mesmo carinho que oferece aos outros.
    Seu valor não depende da sua produtividade.
    Não precisa caber onde te apertam.
    Comemore as suas vitórias, mesmo as discretas.
    Você é uma obra em andamento, e já há muito de bonito nela.
    Fale com você como falaria com alguém que ama.
    A sua história não precisa parecer com a de ninguém.
    Um elogio recebido pode ser só agradecido, sem desculpas.
    Você aprendeu muito desde o ano passado.
    Estabelecer limites é cuidar de si.
    Sua presença faz diferença em algum lugar.
    Confie no que você já sabe fazer.
  `),
  ...group('CALMA', 'ANY', `
    Inspire contando até quatro e solte o ar contando até seis.
    Um minuto de cada vez já é suficiente agora.
    Pensamento não é previsão.
    Observe cinco coisas ao seu redor e volte para o presente.
    Você pode sentir pressa sem precisar correr.
    O que está nas suas mãos agora? Comece só por isso.
    Solte a mandíbula, baixe os ombros, respire.
    Está tudo bem não ter resposta ainda.
    Uma caminhada curta muda o volume dos pensamentos.
    Dias difíceis passam, mesmo os que parecem longos.
    Conversar com alguém pode aliviar o peso.
    Se a angústia não passar, buscar um profissional é um ato de cuidado.
  `),
];
