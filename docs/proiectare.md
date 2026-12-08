# RouteBridge · Proiectarea sistemelor software

**Guidea Anatolie Anatolii · TI-261M**

**Tema** — Platformă software pentru optimizarea rutelor de livrare și integrarea cu sisteme CRM

**English** — Software Platform for Delivery Route Optimization and CRM Integration

## Sistemul

RouteBridge centralizează comenzile din fișiere și integrări CRM pentru o companie cu flotă proprie. Dispecerul verifică adresele și repartizează livrările pe vehicule și ture, respectând capacitatea și ferestrele de timp. Curierul descarcă ruta și salvează rezultatele și dovezile inclusiv când pierde conexiunea. Dispecerul vede execuția, retururile și reconcilierea. Financiarul urmărește rambursurile.

Browserul rulează interfața React și PWA-ul. API-ul Spring Boot validează și persistă operațiunile în PostgreSQL cu PostGIS. Un worker cu OR-Tools calculează planul pe o matrice de distanțe și durate. Demo-ul folosește un graf schematic. O instalare configurată poate folosi OSRM. Service worker-ul gestionează fișierele interfeței, iar IndexedDB păstrează ruta și coada locală.

![Secvența de la planificare la sincronizare](uml/10-flux-demonstratie.svg)

## Șabloane creaționale

### Singleton

**Problema.** Planificarea și dispeceratul au nevoie de aceeași configurare de rutare și de reutilizarea clientului HTTP.

**Alegere și implementare.** Spring creează un singur bean `Roads` per context, prin domeniul implicit al `@Component`. Injectarea prin constructor oferă aceeași instanță claselor `Planning`, `Operations` și `OpsMetrics`. Fiecare replică are propriul context. Testul `planningAndDispatchUseTheSameRoadsBean` verifică identitatea instanțelor injectate. [Roads](../backend/src/main/java/md/routebridge/Roads.java) · [Planning](../backend/src/main/java/md/routebridge/Planning.java) · [Operations](../backend/src/main/java/md/routebridge/Operations.java) · [Test de integrare](../backend/src/test/java/md/routebridge/CrmRecoveryTest.java)

![Singleton](uml/01-singleton.svg)

### Builder

**Problema.** Importul CSV primește separatori diferiți, iar parserul are nevoie de un format complet configurat.

**Alegere și implementare.** `FileImport.csv` pornește de la `CSVFormat.DEFAULT`, configurează separatorul prin builderul Commons CSV și construiește formatul înainte de parsare. Fluxul de previzualizare și testele de import folosesc acest cod. [FileImport](../backend/src/main/java/md/routebridge/FileImport.java) · [Test CSV și XLSX](../tests/test_pilot.py)

```java
CSVFormat.DEFAULT.builder().setDelimiter(delimiter).get().parse(new StringReader(csv))
```

![Builder](uml/02-builder.svg)

### Prototype

**Problema.** Solverul are nevoie de o variantă editabilă a datelor de planificare, cu mai puține câmpuri decât instantaneul păstrat pentru revizie.

**Alegere și implementare.** `Planning.solverInput` pornește de la `snapshot.deepCopy()`, curăță câmpurile interne și coordonatele și adaugă matricea. Modificarea nodurilor copiate păstrează instantaneul original. Matricea calculată ulterior este comună cu verificarea restricțiilor rutiere, care poate actualiza muchiile înaintea unui nou calcul. [Planning](../backend/src/main/java/md/routebridge/Planning.java) · [Test de izolare a copiei](../backend/src/test/java/md/routebridge/PlanningPrototypeTest.java)

![Prototype](uml/03-prototype.svg)

## Șabloane structurale

### Adapter

**Problema.** Fișierele externe au coloane și tipuri proprii, iar coada internă acceptă elemente în contractul canonic de livrare.

**Alegere și implementare.** `FileImport.open` citește CSV/XLSX și stabilește maparea. `normalize` adaptează fiecare `Row` la obiectul JSON canonic. Același adaptor deservește previzualizarea și confirmarea, iar `FileImport.commit` transmite lotul la `Imports.queue`. [FileImport](../backend/src/main/java/md/routebridge/FileImport.java) · [Imports](../backend/src/main/java/md/routebridge/Imports.java)

![Adapter](uml/04-adapter.svg)

### Facade

**Problema.** Planificarea trebuie să obțină matricea, traseul și soluția din sisteme cu interfețe diferite.

**Alegere și implementare.** `Roads` expune `planMatrix`, `geometry` și `solve`. `Planning.process` folosește fațada pentru a limita dependențele de cache-ul matricelor, graful demo, OSRM și protocolul HTTP al solverului. Backendul verifică apoi constrângerile soluției. [Roads](../backend/src/main/java/md/routebridge/Roads.java) · [Planning](../backend/src/main/java/md/routebridge/Planning.java)

![Facade](uml/05-facade.svg)

### Proxy

**Problema.** Browserul curierului trebuie să poată redeschide interfața când rețeaua cade.

**Alegere și implementare.** `sw.js` este un proxy de cache pentru navigare și resurse statice eligibile. Interceptează `fetch`, reia shell-ul din Cache Storage dacă navigarea eșuează și trece cererile API prin calea obișnuită a browserului. Ruta și rezultatele sunt păstrate în IndexedDB de modulul `offline.ts`. Înregistrarea service worker-ului se activează în buildul de producție. [Service worker](../web/public/sw.js) · [Înregistrare](../web/src/main.tsx) · [Test în browser](../tests/pwa-offline-browser.mjs)

![Proxy](uml/06-proxy.svg)

## Șabloane comportamentale

### Command

**Problema.** Importul, planificarea și sincronizarea CRM trebuie executate asincron, cu stare și reîncercare după terminarea cererii HTTP.

**Alegere și implementare.** `Jobs.create` persistă tipul și datele operației. `Jobs.schedule` preia comanda și construiește `Jobs.Work`; executorul invocă `Jobs.Command.execute`. Fiecare constantă identifică receptorul și acțiunea. `PLAN` apelează `Planning.process`, `IMPORT` apelează `Imports.process`, iar cele două comenzi CRM apelează `Crm.process` și `Crm.write`. Numele salvate și mecanismul de reîncercare sunt comune cu joburile existente. [Jobs](../backend/src/main/java/md/routebridge/Jobs.java) · [Teste de progres și anulare](../backend/src/test/java/md/routebridge/PlanningProgressTest.java)

![Command](uml/07-command.svg)

### Observer

**Problema.** Reconectarea se poate întâmpla oricând, inclusiv când curierul are rezultate în așteptare.

**Alegere și implementare.** În `useEffect`, `Courier` se abonează la evenimentele `online` și `offline` ale browserului și își retrage callbackurile la demontare. La reconectare, callbackul apelează `reload`, iar `flush` sincronizează evenimentele și dovezile. [Courier](../web/src/Courier.tsx) · [Coadă și sincronizare](../web/src/offline.ts) · [Test în browser](../tests/pwa-offline-browser.mjs)

![Observer](uml/08-observer.svg)

### Template Method

**Problema.** Politica de cereri trebuie aplicată în ciclul standard de filtrare, în același punct pentru cererile eligibile.

**Alegere și implementare.** Spring păstrează algoritmul `OncePerRequestFilter.doFilter`. `RequestPolicy` specializează pasul `doFilterInternal`, adaugă `X-Request-Id` și `Cache-Control: no-store`, aplică limitele unde este cazul și apelează `FilterChain.doFilter` pentru cererile acceptate. [RequestPolicy](../backend/src/main/java/md/routebridge/Identity.java)

![Template Method](uml/09-template-method.svg)

Sursele editabile ale diagramelor sunt în [directorul UML](uml/).

## Demonstrație

1. Pornește mediul sintetic conform [README](../README.md#pornește-demonstrația-locală). În dispecerat deschide **Importă livrări** și previzualizează un fișier CSV. Arată maparea la identificatorul livrării și punctul de verificare a adresei.
2. Folosește livrările demonstrative ale zilei. Apasă **Planifică rutele → Calculează planul**. În Network inspectează `POST /v1/planning-jobs`, răspunsul **202**, antetul `X-Request-Id` și starea **DONE**. Arată harta și ordinea opririlor, apoi apasă **Publică planul**.
3. Deschide **Curier 1** într-un profil separat cât timp browserul este online. Așteaptă descărcarea rutei, acceptă ruta și confirmă încărcarea.
4. În DevTools treci **Offline** și reîncarcă pagina. Apasă **Începe serviciul** la o oprire activă. Revino online și verifică cererea `POST /v1/driver/event-batches` și rezultatul **ACCEPTED**.
5. Deschide exemplele din cod și arată relațiile din UML. Pentru import arată Builder și Adapter. Pentru planificare arată Singleton, Prototype, Facade, Command și Template Method. Pentru curierul offline arată Proxy și Observer.
