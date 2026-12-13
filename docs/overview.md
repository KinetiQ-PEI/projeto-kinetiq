# KinetiQ: visão geral

Este documento explica o projeto sem detalhes técnicos: que problema resolve, para quem, como é um dia
normal na frota e porque é que a solução está organizada assim. A implementação está explicada no
[README](../README.md) e nos outros ficheiros de `docs/`.

## 1. O problema

**De onde parte o projeto.** A [mariaBike](https://mariabike.com/en/) (um projeto PRR do grupo MHS) já
recolhe muitos dados das suas bicicletas elétricas: sensores na bicicleta, smartwatch, app e nuvem. O que
falta é um sistema que junte esses dados e os transforme em decisões: onde está cada bicicleta, qual
precisa de atenção, como a frota está a ser usada. As soluções que existem no mercado ficam-se pelo GPS e
pela bateria. Não acompanham a vida de cada bicicleta, não analisam o uso e são fechadas, por isso
acrescentar um módulo novo (CO₂, previsão de avarias) obriga a refazê-las.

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
problema e quem a está a usar. A frota pessoal está nos objetivos desde o início do projeto ("frotas
empresariais e proprietários individuais"). É a escala mais pequena em que o sistema tem de funcionar.

**O resultado que queremos:**

- Quem gere a frota vê num só sítio, a qualquer momento, onde está cada bicicleta, em que estado está e
  quais precisam de atenção.
- Quem pedala pega numa bicicleta livre com o telemóvel e devolve-a sem ter de combinar nada com ninguém.
- A frota dá os números para decidir onde pôr bicicletas e se vale a pena comprar mais.
- Podem juntar-se módulos novos sem mexer no que já existe. Para o provar, há pelo menos dois serviços
  de valor acrescentado (CO₂ evitado e análise de utilização), um módulo de relatórios (BI) e um de
  aprendizagem automática (ML).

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
   manutenção, e o mapa com cada uma no seu hub *(previsto: hoje o mapa é um desenho provisório)*. Há
   poucas no hub da estação, onde chega o comboio da manhã.
2. **9h00. A Ana, funcionária, precisa de ir à biblioteca.** No hub da estação, abre a app, lê o código QR
   de uma bicicleta e a viagem começa *(previsto: a app ainda não está ligada ao sistema)*. A bicicleta passa a "em uso" e mais ninguém a pode levar.
3. **Durante a viagem**, a Rita vê a bicicleta a andar no mapa *(previsto: hoje só atualiza ao recarregar
   a página)*. A app da Ana mostra a velocidade, a bateria
   e a autonomia que resta *(previsto: hoje mostra valores de exemplo)*.
4. **9h10. A Ana atravessa o estaleiro de obras**, uma zona onde as bicicletas não podem entrar. O sistema
   gera um alerta e a Rita vê-o no site *(previsto)*.
5. **9h15. A Ana sente o travão a falhar.** Na app, termina a viagem com "Reportar avaria" e escreve o que
   se passa. A bicicleta sai logo de circulação e ninguém a consegue levar até ser vista. A Rita vê-a no
   mapa, marcada como avariada, no sítio onde ficou *(previsto na app: hoje a avaria só pode ser reportada
   diretamente na API)*.
6. **11h00. A bicicleta é reparada** e volta a ficar disponível, e a avaria fica no histórico da bicicleta.
   *Quem faz este passo, e com que detalhe, está em discussão: ver a questão sobre a manutenção.*
7. **Ao longo do dia**, as bicicletas que ficam com pouca bateria ou deixam de dar sinal geram alertas
   *(previsto)*.
8. **18h00. A Inês, analista, vê o resumo do dia:** viagens em curso, duração média das viagens e
   bicicletas por zona. Com mais histórico, vê também as horas de pico, os hubs com falta de bicicletas e
   o CO₂ evitado *(previsto)*.
9. **No telemóvel, a Ana vê** as viagens que fez e quanto CO₂ poupou *(previsto: hoje mostra valores de
   exemplo)*.

## 4. Como a solução está organizada

Cada bloco existe por causa de uma necessidade da frota. A figura segue o
[desenho da arquitetura](architecture.png) da equipa: cada caixa diz primeiro para que serve e, entre
parênteses, com que tecnologia. As caixas a tracejado são previstas e ainda não estão feitas.

```mermaid
flowchart LR
    subgraph FONTES["Fontes de dados"]
        ESP["Sensores nas bicicletas<br/>(ESP32, HeartBox)"]
        SIM["Bicicletas simuladas<br/>(simulador)"]
    end

    subgraph RT["Caminho em tempo real"]
        MQTT["Receber as leituras<br/>(MQTT)"]
        SRC["Passar para o canal<br/>(MQTT Source)"]
        TP["Validar as leituras<br/>(Telemetry Processing)"]
        ISINK["Guardar no histórico<br/>(InfluxDB Sink)"]
        WS["Enviar ao vivo<br/>(WebSocket)"]
    end

    KAFKA[["Canal de eventos<br/>(Kafka)"]]

    subgraph OP["Caminho operacional"]
        FM["Gestão da frota<br/>(Fleet Management)"]
        ML["Anomalias e previsão<br/>(ML)"]
        BI["Relatórios<br/>(BI)"]
        CORE["API para os clientes<br/>(Core API)"]
        JDBC["Guardar alertas e eventos<br/>(JDBC Sink)"]
        KC["Login e papéis<br/>(Keycloak)"]
    end

    subgraph DADOS["Dados"]
        INFLUX[("Histórico das leituras<br/>(InfluxDB)")]
        PG[("Estado da frota e zonas<br/>(PostgreSQL + PostGIS)")]
    end

    GW["Entrada única<br/>(API Gateway + reverse proxy)"]

    subgraph CLIENTES["Quem usa"]
        WEB["Site de gestão<br/>operador, técnico, analista"]
        APP["App do rider"]
    end

    ESP --> MQTT
    SIM --> MQTT
    MQTT --> SRC --> KAFKA
    KAFKA <--> TP
    KAFKA --> ISINK --> INFLUX
    KAFKA --> WS
    KAFKA <--> FM
    KAFKA --> JDBC --> PG
    FM --> PG
    INFLUX --> ML
    INFLUX --> BI
    ML --> KAFKA
    FM --> CORE
    BI --> CORE
    KC --> PG
    CORE --> GW
    WS --> GW
    KC -.- GW
    GW <--> WEB
    GW <--> APP

    classDef planned stroke-dasharray: 5 5
    class WS,ML,BI,CORE,JDBC planned
```

O site e a app falam com a entrada única. O login continua a ser feito diretamente na página do serviço de login.

Para cada bloco: a necessidade, a decisão que tomámos por causa dela e só depois a tecnologia.

- **Receber as leituras.** Os dispositivos são pequenos, gastam pouca bateria, estão em redes instáveis e
  enviam uma leitura a cada poucos segundos. Por isso, usamos um protocolo leve feito para dispositivos,
  em que o dispositivo só envia e não precisa de saber quem vai ler. *Tecnologia: MQTT (Mosquitto),
  que as placas da HeartBox já usavam.*
- **Canal de eventos.** Várias partes do sistema precisam das mesmas leituras (validação, histórico, mapa,
  alertas), cada uma ao seu ritmo. Se uma estiver em baixo, não pode perder nada nem atrasar as outras.
  Por isso, tudo passa por um registo central que guarda as mensagens durante dias e deixa cada parte
  retomar onde ficou. Assim podemos juntar um módulo novo (CO₂, previsão) sem mexer nos que já existem.
  *Tecnologia: Apache Kafka, com Kafka Connect para ligar o MQTT e as bases de dados sem código nosso.*
- **Validar as leituras.** Um dispositivo com defeito ou um GPS que salta não pode estragar o histórico
  nem o mapa. Por isso, cada leitura é verificada antes de alguém a usar, e as rejeitadas ficam guardadas
  à parte para se perceber o que correu mal. *Tecnologia: serviço Telemetry Processing (Spring Boot).*
- **Histórico das leituras.** As estatísticas e a previsão precisam de meses de leituras e de perguntas
  como "qual foi a média por hora esta semana". Por isso, usamos uma base de dados feita para valores ao
  longo do tempo. Guarda o detalhe durante 30 dias e as médias por hora durante mais de um ano.
  *Tecnologia: InfluxDB.*
- **Gestão da frota.** O estado de cada bicicleta tem regras que nunca se podem quebrar: uma bicicleta em
  uso tem exatamente uma viagem, e uma avariada não pode ser levada. O mapa precisa de saber em que zona
  está cada bicicleta. Por isso, há um só serviço que muda o estado, com as regras num só sítio, e uma base
  de dados que também as garante e sabe trabalhar com zonas. O serviço também lê as leituras validadas,
  para saber a última posição e a zona de cada bicicleta e registar as viagens. *Tecnologia: serviço Fleet
  Management (Spring Boot), PostgreSQL com PostGIS.* Há duas bases de dados porque respondem a perguntas diferentes: "como
  está a frota agora" e "o que aconteceu ao longo do tempo". Ver a questão sobre a última posição.
- **Login e papéis.** Cada pessoa só vê o que o seu papel permite, e não queremos guardar passwords nós
  próprios. Por isso, a identidade fica num serviço dedicado e os nossos serviços só confirmam quem fez o
  pedido. *Tecnologia: Keycloak.*
- **Alertas** *(previsto)*. Zona proibida, bateria baixa, perda de sinal: alguém tem de saber sem estar a
  olhar para o mapa. Os alertas são publicados no canal de eventos, pelo módulo de ML ou por regras
  sobre as leituras, e guardados para o site os mostrar. Que alertas ter é uma questão em aberto.
- **Atualizações ao vivo** *(previsto)*. O mapa e a app têm de mostrar a frota a mexer sem estarem
  sempre a perguntar ao servidor. Por isso, o servidor envia as mudanças a quem está a ver.
  *Tecnologia: serviço WebSocket.*
- **Análise e previsão** *(previsto)*. Horas de pico, falta de bicicletas por hub, CO₂ evitado e
  anomalias. São módulos à parte que leem o histórico, para não pesarem na gestão da frota. *Tecnologia:
  Python (ML) e um módulo de BI.*
- **Entrada única e API para os clientes** *(a API para os clientes é prevista)*. O site e a app precisam
  de dados de vários serviços (estado da frota, relatórios). Um só ponto de entrada recusa logo os pedidos
  sem login válido e deixa os serviços mudar sem mexer nos clientes, e uma API junta os dados de vários
  serviços. *Tecnologia: API Gateway (Spring Cloud Gateway) e Core API, atrás de um reverse proxy.*
- **Site de gestão e app.** Quem gere a frota precisa de um ecrã grande, com mapa e tabelas. Quem pedala
  precisa do telemóvel, para ler o QR durante a viagem. *Tecnologia: React (site) e Flutter (app, Android
  e iOS com o mesmo código).*

**Detalhe técnico:** [desenho da arquitetura](architecture.png), [modelos de dados](data-model.md),
[validação da telemetria](telemetry-processing.md), [gravação da telemetria](telemetry-storage.md) e
[Fleet Management](../backend/fleet-management/README.md).

## 5. Condicionantes

Não definem o problema, mas limitam a solução:

- **RGPD.** A posição de quem pedala é um dado pessoal. Por isso, o detalhe das leituras fica só 30 dias
  (depois ficam médias por hora, por bicicleta), as viagens 90 dias e o histórico de eventos 400 dias. Os
  nomes e emails ficam só no serviço de login, e as restantes tabelas guardam um identificador sem nome.
  O direito ao esquecimento apaga as viagens e os eventos de uma pessoa. As regras de limpeza e de
  esquecimento já existem na base de dados, mas falta corrê-las automaticamente *(previsto)*.
- **Dados de saúde.** O batimento cardíaco da HeartBox é um dado de saúde, uma categoria especial no RGPD.
  Só se pode recolher com consentimento explícito. Hoje não o guardamos (ver a questão 8).
- **Hardware.** Temos um conjunto de placas da HeartBox. As placas não dizem a que caixa pertencem, por
  isso duas caixas ao mesmo tempo misturam os dados. Na universidade, a rede eduroam não deixa as placas
  falar com o portátil, e temos de usar um hotspot.
- **Licença.** O connector que grava o histórico tem uma licença de avaliação, que não é open source.
  Proposta da equipa: mantê-lo por agora, com o Telegraf (open source) como alternativa.

## 6. Questões em aberto

Estas são as perguntas que o orientador fez no email de 11/12. Para cada uma pomos o que existe hoje,
as opções e o que a equipa sugere. **Nada disto está decidido.**

### 1. App móvel: para quem e para quê?

**Hoje:** a app é do rider. Serve para ler o QR e começar a viagem, ver a viagem, terminá-la, reportar
uma avaria e ver o CO₂ poupado. A frota pessoal está nos objetivos desde a MS1, e nessa altura a
arquitetura previa um painel de uso pessoal. Os Termos e Condições também têm uma parte para clientes
particulares.

- **A. Só para o rider, como hoje.** Ganha-se: um só utilizador, com uma app simples. Perde-se: na família,
  o dono só vê a frota no site.
- **B. Rider + uma vista do dono no telemóvel.** Ganha-se: encaixa na família, onde o dono não está num
  escritório. Perde-se: mais ecrãs e papéis na app.
- **C. Sem app: o QR abre uma página web.** Ganha-se: nada para instalar. Perde-se: os dados ao vivo e o
  reporte de avarias ficam piores, e deita-se fora trabalho já feito.

**Sugestão da equipa:** A para a MS4. B se a família passar a ser um caso a suportar. *Por decidir com o orientador.*

### 2. Testes de stress e escalabilidade: em que escala?

**Hoje:** 5 bicicletas simuladas, uma leitura a cada 2 segundos (nos testes de ingestão, uma por segundo). Os pedidos ao servidor foram testados com
205 bicicletas e 5 000 viagens. Os requisitos pedem 500 leituras por segundo.

- **A. Campus: até 500 bicicletas** (cerca de 500 leituras por segundo). Ganha-se: é o caso principal e
  bate com os requisitos. Perde-se: não mostra o comportamento a nível de cidade.
- **B. Cidade: milhares de bicicletas.** Ganha-se: prova a escalabilidade a sério. Perde-se: é preciso
  mais máquinas e tempo, e não é o nosso caso de uso.
- **C. Aumentar a carga até o sistema falhar.** Ganha-se: ficamos a saber o limite, seja ele qual for.
  Perde-se: o resultado depende da máquina onde corre.

**Sugestão da equipa:** A como objetivo e C para saber a margem. A família (5 bicicletas) é o caso mais
pequeno e já funciona hoje. *Por decidir com o orientador.*

### 3. Demonstração da MS4: qual é o cenário?

**Hoje:** não está definido. A [secção 3](#3-um-dia-na-frota) é a nossa proposta de história. No
calendário da equipa, a MS4 inclui o módulo de CO₂ e a análise de utilização.

- **A. "Um dia na frota"**, com 5 bicicletas simuladas e um telemóvel real com a app. Ganha-se: mostra o
  problema de ponta a ponta. Perde-se: os passos previstos ficam de fora ou aparecem simulados.
- **B. A + as placas da HeartBox numa bicicleta real.** Ganha-se: dados de hardware real. Perde-se: risco
  na demo (rede, placas) e depende da questão 8.
- **C. Foco na robustez:** desligar serviços a meio e mostrar que não se perde nada. Ganha-se: prova a
  qualidade técnica. Perde-se: diz pouco sobre o problema da frota.

**Sugestão da equipa:** A, terminando com as estatísticas e o CO₂ do dia (passos 8 e 9), e com um
momento de C (desligar um serviço e ver a frota a recuperar). *Por decidir com o orientador.*

### 4. Porquê guardar a última posição no PostgreSQL, se o InfluxDB aceita consultas?

**Hoje:** a última posição de cada bicicleta fica no PostgreSQL. O mapa precisa de saber em que zona está
cada bicicleta (proibida, hub, área do campus) e de a juntar ao estado e às avarias numa só consulta. Isso
é calculado uma vez, quando a leitura chega. O site volta a pedir os dados a cada 30 segundos.

- **A. Manter no PostgreSQL.** Ganha-se: a zona é calculada uma vez e a consulta do mapa é simples.
  Perde-se: há uma cópia a mais da posição.
- **B. Ler a última posição do InfluxDB e calcular a zona no serviço.** Ganha-se: uma só fonte para as
  posições. Perde-se: a lógica das zonas sai da base de dados e cada pedido do mapa junta duas bases.
- **C. Cache no site, com as atualizações ao vivo.** Ganha-se: menos pedidos ao servidor. Perde-se:
  continua a precisar de A ou B para quando o site abre.

**Sugestão da equipa:** A agora, e C quando as atualizações ao vivo existirem. *Por decidir com o orientador.*

### 5. Alertas: que alertas? Da frota ou de uma família?

**Hoje:** os tipos estão definidos (bateria baixa, zona proibida, manutenção necessária, perda de sinal,
anomalia do ML), e o site já mostra alertas. Mas ainda nada os gera.

- **A. Alertas da frota para o operador:** bateria baixa, zona proibida, sem sinal e avaria reportada.
  Ganha-se: responde aos problemas da secção 1. Perde-se: na família, não diz nada ao dono no telemóvel.
- **B. A + alertas pessoais para o dono:** a bicicleta saiu de casa fora de horas (furto?), ou uma queda
  detetada pela HeartBox. Ganha-se: dá valor à família. Perde-se: precisa de notificações no telemóvel e
  de regras por pessoa.
- **C. Só anomalias detetadas pelo ML.** Ganha-se: alertas mais "inteligentes". Perde-se: precisa de
  histórico para treinar, e não estaria pronto para a MS4.

**Sugestão da equipa:** A para a MS4, com regras simples e configuráveis. O ML vem depois. *Por decidir
com o orientador.*

### 6. Manutenção: faz sentido gerir as reparações?

**Hoje:** há tickets. São abertos pelo operador, por um alerta ou pelo rider. Um técnico aceita o ticket
e resolve-o, e a bicicleta fica reparada ou é retirada da frota.

- **A. Manter como está.** Ganha-se: o trabalho já está feito e testado. Perde-se: uma empresa (ou um
  pai) não gere uma oficina, porque a reparação é feita fora.
- **B. Simplificar.** A avaria é registada com o motivo, a bicicleta fica indisponível e o operador
  volta a pô-la disponível (ou retira-a) depois da reparação. Tudo fica no histórico e deixa de haver o
  papel de técnico. Ganha-se: responde ao problema (saber, tirar de circulação, lembrar) sem gerir a
  reparação. Perde-se: é preciso alterar o código e os requisitos (o técnico era um ator).
- **C. Só marcar como "avariada", sem histórico.** Ganha-se: o mínimo possível. Perde-se: deixa de se
  saber que bicicletas avariam muitas vezes.

**Sugestão da equipa:** B. *Por decidir com o orientador.*

### 7. Estatísticas da frota: quais?

**Hoje:** bicicletas por estado, viagens em curso e a variação face a ontem, duração média das viagens e
bicicletas por zona. O histórico já guarda, por hora e por bicicleta, a velocidade média, a bateria média
e os km feitos.

- **A. Estatísticas de utilização**, que respondem a perguntas do dono:
  - Tenho bicicletas a mais? (percentagem do tempo em uso)
  - Onde e quando fazem falta? (viagens por hub e por hora)
  - Quais estão paradas há dias?

  Ganha-se: ligadas ao problema da secção 1. Perde-se: pouco, porque os dados já existem.
- **B. A + sustentabilidade:** km pedalados e CO₂ evitado, por pessoa e no total. Ganha-se: útil para
  relatórios da empresa. Perde-se: o cálculo do CO₂ tem de ser definido e explicado.
- **C. A + previsão de procura por hub (ML).** Ganha-se: ajuda a decidir para onde levar bicicletas.
  Perde-se: precisa de semanas de histórico, e não estaria pronto para a MS4.

**Sugestão da equipa:** A e B na MS4, como está no calendário da equipa, e C depois. *Por decidir
com o orientador.*

### 8. HeartBox: o que fazer com as medidas?

**Hoje:** as placas medem o batimento cardíaco, as quedas, a temperatura (câmara térmica), a distância a
obstáculos e o GPS. Os dados chegam ao sistema, mas são ignorados: não seguem o formato das bicicletas
nem dizem a que bicicleta pertencem.

- **A. Usar só o GPS**, como prova de que o sistema funciona com hardware real. Ganha-se: simples, e sem
  dados de saúde. Perde-se: o resto das placas fica sem uso.
- **B. A + deteção de quedas como alerta de segurança.** Ganha-se: dá valor real (alguém caiu e precisa
  de ajuda), sobretudo na família. Perde-se: é preciso associar a placa a uma bicicleta e ter uma
  notificação.
- **C. B + batimento cardíaco e esforço na app do rider.** Ganha-se: aproveita o projeto de PECI. Perde-se:
  dados de saúde, com consentimento explícito, e não resolve o problema da frota.

**Sugestão da equipa:** A, e B se houver tempo. C fica fora do âmbito. *Por decidir com o orientador.*
