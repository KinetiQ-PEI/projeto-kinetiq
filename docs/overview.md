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
    class WS,ML,BI,CORE,JDBC,GW planned
```

Enquanto a entrada única não existe, o site e a app falam diretamente com a gestão da frota e com o login.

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
- **API para os clientes e entrada única** *(previstas)*. O site e a app precisam de dados de vários
  serviços (estado da frota, relatórios). Uma API junta-os, e um só ponto de entrada trata da segurança e
  deixa os serviços mudar sem mexer nos clientes. *Tecnologia: Core API e API Gateway, atrás de um reverse
  proxy.*
- **Site de gestão e app.** Quem gere a frota precisa de um ecrã grande, com mapa e tabelas. Quem pedala
  precisa do telemóvel, para ler o QR durante a viagem. *Tecnologia: React (site) e Flutter (app, Android
  e iOS com o mesmo código).*

**Detalhe técnico:** [desenho da arquitetura](architecture.png), [modelos de dados](data-model.md),
[validação da telemetria](telemetry-processing.md), [gravação da telemetria](telemetry-storage.md) e
[Fleet Management](../backend/fleet-management/README.md).
