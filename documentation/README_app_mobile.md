# Application Mobile Android - Dronues

L'application mobile sert de station de contrôle au sol. Elle a été conçue pour offrir une expérience "Cockpit" immersive avec des jauges en temps réel et un retour haptique avancé.

## Architecture du Code

L'application utilise l'architecture **MVVM (Model-View-ViewModel)** et **Kotlin Coroutines**.

### Packages Principaux
- `com.dronecontroller.model` : Contient la classe `DroneState` (état du drone) et les méthodes d'aide à l'affichage.
- `com.dronecontroller.network` : Contient `UdpManager` (gestion de la connexion UDP, envoi/réception JSON).
- `com.dronecontroller.ui` : 
  - `DroneViewModel` : Cœur de la logique métier, maintient les boucles d'envoi et de télémétrie.
  - Vues personnalisées (`GaugeView`, `JoystickView`, `TelemetryGraphView`, `CompassView`).
  - `HapticHelper` : Gestion centralisée des retours vibratoires.
- `MainActivity.kt` : Lie les vues XML au `DroneViewModel` et configure l'interface plein écran paysage.

### Vues Personnalisées (Custom Views)
- **GaugeView** : Affiche les jauges circulaires (Batterie, Altitude, Vitesse, Signal) avec des arcs animés et des changements de couleur dynamiques.
- **JoystickView** : Contrôles tactiles (Pitch/Roll à droite, Throttle/Yaw à gauche) avec effet "Glow" et retour au centre automatique (sauf pour le Throttle).
- **TelemetryGraphView** : Dessine un graphique glissant en temps réel pour l'altitude et la vitesse.
- **CompassView** : Boussole animée indiquant le cap actuel.

## Protocole de Communication (JSON)
L'application communique avec l'ESP32 en utilisant des paquets UDP contenant du JSON.

**Exemple d'envoi de commande (App -> ESP32) :**
```json
{"cmd":"CTRL","t":1500,"r":1500,"p":1500,"y":1500}
```
**Exemple de réception (ESP32 -> App) :**
```json
{"bat":78,"vbat":11.8,"alt":12.5,"spd":3.2,"tmp":28.5,"hdg":145.0,"sig":95,"arm":1}
```

## Compilation et Déploiement

### Prérequis
- Android Studio (Iguana ou version ultérieure recommandée).
- JDK 17 (configuré dans Gradle).
- Android SDK API niveau 34.

### Étapes de compilation en ligne de commande (Windows)
1. Ouvrir un terminal (PowerShell ou Command Prompt) dans le dossier racine du projet `Dronues`.
2. Exécuter la commande suivante pour générer l'APK de release :
   ```bash
   .\gradlew assembleRelease
   ```
3. L'APK généré se trouvera dans :
   `app\build\outputs\apk\release\Dronues-v1.0.apk` (ou similaire, basé sur la configuration build.gradle).

### Installation sur un téléphone
1. Activer le "Débogage USB" dans les options de développement de votre téléphone Android.
2. Connecter le téléphone en USB.
3. Exécuter la commande `adb` :
   ```bash
   adb install app\build\outputs\apk\release\Dronues-v1.0.apk
   ```

## Configuration (IP et Port)
Par défaut, l'application tente de se connecter à l'IP du point d'accès de l'ESP32 : **192.168.4.1** sur le port **4210**.
- Vous pouvez cliquer sur le bouton "192.168.4.1" (au centre de l'écran principal) pour modifier manuellement l'adresse IP si besoin.
- La dernière IP saisie est mémorisée via les `SharedPreferences`.
