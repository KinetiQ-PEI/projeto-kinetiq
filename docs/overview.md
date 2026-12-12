# KinetiQ: visão geral

Este documento explica o projeto sem detalhes técnicos: que problema resolve, para quem, como é um dia
normal na frota e porque é que a solução está organizada assim. A implementação está explicada no
[README](../README.md) e nos outros ficheiros de `docs/`.

## 1. O problema

Uma empresa com um campus grande quer que os funcionários se desloquem entre edifícios de bicicleta.
Compra umas dezenas de bicicletas elétricas e distribui-as por vários pontos de recolha (hubs) no campus.
Qualquer funcionário pega numa bicicleta livre, usa-a e deixa-a num hub.

Sem um sistema, isto torna-se rapidamente difícil de organizar:

- **Ninguém sabe onde estão as bicicletas.** Quem precisa de uma não sabe se há alguma livre perto, e quem
  gere a frota não sabe se estão todas no campus.
- **As avarias passam despercebidas.** Uma bicicleta com o travão estragado ou sem bateria fica num canto
  até alguém reparar. Quando alguém avisa, é preciso ir à procura dela.
- **Não se sabe quem usa o quê.** Combinar quem leva que bicicleta, e saber quem a tinha quando aconteceu
  alguma coisa, depende de mensagens e de memória.
- **Não há números para decidir.** A empresa não sabe se tem bicicletas a mais ou a menos, em que hubs
  fazem falta, nem se o investimento está a ser aproveitado.

**O mesmo problema, em pequeno: uma família.** Um pai compra cinco bicicletas, uma para cada pessoa da
casa. Não há hubs nem turnos, mas as perguntas são as mesmas: onde está cada bicicleta, se alguma tem um
problema e quem a está a usar. É a escala mais pequena em que o sistema tem de funcionar.

**O resultado que queremos:** quem gere a frota vê num só sítio, a qualquer momento, onde está cada
bicicleta, em que estado está e quais precisam de atenção. Quem pedala pega numa bicicleta livre com o
telemóvel e devolve-a sem ter de combinar nada com ninguém. Com o tempo, a frota dá os números para
decidir onde pôr bicicletas e se vale a pena comprar mais.

Para isso, cada bicicleta leva um pequeno dispositivo que envia a posição, a velocidade e a bateria a cada
poucos segundos. É a partir destas leituras que o sistema sabe o que se passa na frota. Nos testes usamos
bicicletas simuladas e as placas de sensores da HeartBox, de um projeto de PECI.

## 2. Quem usa e para quê

| Quem | O que precisa | Onde |
|---|---|---|
| **Operador da frota** | Ver de relance quantas bicicletas estão livres, em uso ou avariadas, e onde estão. Saber quando alguma precisa de atenção. Registar bicicletas novas e retirar as que chegaram ao fim de vida. | Site de gestão |
| **Técnico de manutenção** | Saber que bicicletas avariaram e porquê, e devolvê-las à frota depois de reparadas. *Papel em discussão: ver a questão sobre a manutenção.* | Site de gestão |
| **Analista da frota** | Perceber como a frota é usada (horas de pico, hubs com bicicletas a mais ou a menos, CO₂ evitado) para decidir onde as pôr e se é preciso comprar mais. | Site de gestão |
| **Rider** (quem pedala) | Pegar numa bicicleta livre, ver a bateria e a autonomia durante a viagem, terminar a viagem, avisar de uma avaria, e ver as suas viagens e o CO₂ que poupou. | App no telemóvel |
| **Administrador** *(previsto)* | Gerir contas e permissões e configurar os limites dos alertas. | Site de gestão |

Numa família, o pai acumula os papéis de operador e de analista, e toda a gente (ele incluído) é rider.

## 3. Um dia na frota

A história de um dia normal no campus, do início ao fim. É também o guião da demonstração da MS4. Os passos
marcados *(previsto)* ainda não estão feitos.

1. **8h30. A Rita, operadora, abre o site de gestão.** Vê quantas bicicletas estão livres, em uso e em
   manutenção, e o mapa com cada uma no seu hub. Há poucas no hub da estação, onde chega o comboio da manhã.
2. **9h00. A Ana, funcionária, precisa de ir à biblioteca.** No hub da estação, abre a app, lê o código QR
   de uma bicicleta e a viagem começa. A bicicleta passa a "em uso" e mais ninguém a pode levar.
3. **Durante a viagem**, a Rita vê a bicicleta a andar no mapa. A app da Ana mostra a velocidade, a bateria
   e a autonomia que resta *(previsto: hoje mostra valores de exemplo)*.
4. **9h10. A Ana atravessa o estaleiro de obras**, uma zona onde as bicicletas não podem entrar. O sistema
   gera um alerta e a Rita vê-o no site *(previsto)*.
5. **9h15. A Ana sente o travão a falhar.** Na app, termina a viagem com "Reportar avaria" e escreve o que
   se passa. A bicicleta sai logo de circulação e ninguém a consegue levar até ser vista. A Rita vê-a no
   mapa, marcada como avariada, no sítio onde ficou.
6. **11h00. A bicicleta é reparada** e volta a ficar disponível, e a avaria fica no histórico da bicicleta.
   *Quem faz este passo, e com que detalhe, está em discussão: ver a questão sobre a manutenção.*
7. **Ao longo do dia**, as bicicletas que ficam com pouca bateria ou deixam de dar sinal geram alertas
   *(previsto)*.
8. **18h00. A Inês, analista, vê o resumo do dia:** viagens em curso, duração média das viagens e
   bicicletas por zona. Com mais histórico, vê também as horas de pico, os hubs com falta de bicicletas e
   o CO₂ evitado *(previsto)*.
9. **No telemóvel, a Ana vê** as viagens que fez e quanto CO₂ poupou *(previsto: hoje mostra valores de
   exemplo)*.
