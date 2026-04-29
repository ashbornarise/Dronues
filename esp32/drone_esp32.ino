/*
 * ESP32 Drone Controller - Firmware v2.1
 * 
 * Mode: Direct (ESP32 pilote les ESC via PWM)
 * Communication: WiFi UDP avec protocole JSON
 * 
 * Librairies requises : 
 * - ESP32Servo (pour PWM précis)
 * - ArduinoJson (pour le parsing JSON de l'app)
 * 
 * Câblage (Mode Direct 4 ESC) :
 *   Moteur Avant-Gauche (FL)   → GPIO 12
 *   Moteur Avant-Droit (FR)    → GPIO 13
 *   Moteur Arrière-Gauche (RL) → GPIO 14
 *   Moteur Arrière-Droit (RR)  → GPIO 15
 * 
 * Capteur de batterie :
 *   Diviseur de tension (max 12.6V → 3.3V) → GPIO 34
 * 
 * Version 2.1 - NOUVEAU: Flag INIT obligatoire pour éviter les commandes accidentelles
 */

#include <WiFi.h>
#include <WiFiUdp.h>
#include <ESP32Servo.h>
#include <ArduinoJson.h>

// ── Configuration WiFi AP ──────────────────────────────────────────────────
const char* SSID     = "DroneControl";
const char* PASSWORD = "drone1234";

// ── Configuration UDP ──────────────────────────────────────────────────────
const uint16_t UDP_PORT = 4210;
WiFiUDP udp;
char packetBuf[512];

// ── Stockage de l'adresse client ───────────────────────────────────────────
IPAddress remoteIP;
uint16_t remotePort;
bool hasClient = false;

// ── Configuration Moteurs (ESC) ────────────────────────────────────────────
Servo esc[4]; // [0]=FL, [1]=FR, [2]=RL, [3]=RR
const int ESC_PINS[4] = {12, 13, 14, 15};

// ── Configuration Batterie (ADC) ───────────────────────────────────────────
const int BATTERY_PIN = 34;
const float VOLTAGE_DIVIDER_RATIO = 4.03f;

// ── Variables d'état du drone ──────────────────────────────────────────────
bool isArmed = false;
bool isInitialized = false; // ✅ FLAG D'INITIALISATION OBLIGATOIRE
int throttle = 1000;
int roll = 1500;
int pitch = 1500;
int yaw = 1500;

float currentVoltage = 0.0f;
int batteryPercent = 0;
float simulatedAltitude = 0.0f;
float simulatedSpeed = 0.0f;
float simulatedHeading = 0.0f;

// ── Timers / Watchdog ──────────────────────────────────────────────────────
unsigned long lastPacketMs = 0;
const unsigned long WATCHDOG_MS = 500; // Désarmement si aucune commande > 500ms

unsigned long lastTelemetryMs = 0;
const unsigned long TELEMETRY_INTERVAL_MS = 100; // ~10Hz

// ── Prototypes ─────────────────────────────────────────────────────────────
void setupWiFi();
void setupMotors();
void readBattery();
void updateSimulatedTelemetry();
void sendTelemetry();
void handlePacket(char* buf);
void applyMotors();
void stopMotors();

// ============================================================================
// SETUP
// ============================================================================
void setup() {
  Serial.begin(115200);
  delay(1000);
  Serial.println("\n\n--- Dronues ESP32 Booting v2.1 ---");

  setupMotors();
  setupWiFi();

  // ADC setup
  analogReadResolution(12);

  Serial.println("✓ System Ready.\n");
}

// ============================================================================
// LOOP
// ============================================================================
void loop() {
  unsigned long now = millis();

  // 1. Lire les paquets UDP
  int pktSize = udp.parsePacket();
  if (pktSize > 0) {
    remoteIP = udp.remoteIP();
    remotePort = udp.remotePort();
    hasClient = true;

    int len = udp.read(packetBuf, sizeof(packetBuf) - 1);
    packetBuf[len] = '\0';
    lastPacketMs = now;

    Serial.print("📦 Packet reçu de ");
    Serial.print(remoteIP);
    Serial.print(":");
    Serial.println(remotePort);
    Serial.print("   Contenu: ");
    Serial.println(packetBuf);

    handlePacket(packetBuf);
  }

  // 2. Watchdog de sécurité
  if (isArmed && (now - lastPacketMs > WATCHDOG_MS)) {
    isArmed = false;
    stopMotors();
    Serial.println("⚠️  WATCHDOG: DISARM (Signal lost)");
  }

  // 3. Lire la batterie
  readBattery();

  // 4. Mettre à jour la télémétrie (simulée pour l'instant)
  updateSimulatedTelemetry();

  // 5. Envoyer la télémétrie
  if (now - lastTelemetryMs > TELEMETRY_INTERVAL_MS) {
    sendTelemetry();
    lastTelemetryMs = now;
  }

  // 6. Appliquer les commandes aux moteurs
  applyMotors();

  delay(5);
}

// ============================================================================
// FONCTIONS INITIALISATION
// ============================================================================
void setupWiFi() {
  Serial.println("📡 Starting WiFi AP...");
  WiFi.softAP(SSID, PASSWORD);
  Serial.print("📍 AP IP: ");
  Serial.println(WiFi.softAPIP());

  udp.begin(UDP_PORT);
  Serial.println("🔊 UDP listening on port " + String(UDP_PORT));
}

void setupMotors() {
  Serial.println("⚙️  Attaching ESCs...");
  ESP32PWM::allocateTimer(0);
  ESP32PWM::allocateTimer(1);
  ESP32PWM::allocateTimer(2);
  ESP32PWM::allocateTimer(3);

  for (int i = 0; i < 4; i++) {
    esc[i].setPeriodHertz(50);
    esc[i].attach(ESC_PINS[i], 1000, 2000);
    esc[i].writeMicroseconds(1000);
  }
  Serial.println("✓ ESCs initialized");
}

// ============================================================================
// TRAITEMENT RÉSEAU
// ============================================================================
void handlePacket(char* buf) {
  DynamicJsonDocument doc(512);
  DeserializationError err = deserializeJson(doc, buf);

  if (err) {
    Serial.print("❌ JSON ERROR: ");
    Serial.println(err.f_str());
    Serial.print("   Raw: ");
    Serial.println(buf);
    
    // Fallback: Commandes texte simples
    if (strcmp(buf, "INIT") == 0) {
      isInitialized = true;
      throttle = 1000;
      roll = 1500;
      pitch = 1500;
      yaw = 1500;
      isArmed = false;
      Serial.println("✓ ESP32 INITIALIZED (fallback) - Ready to accept commands");
      return;
    }
    else if (strcmp(buf, "ARM") == 0) {
      if (!isInitialized) {
        Serial.println("❌ Cannot ARM: not initialized. Send 'INIT' first!");
        return;
      }
      if (throttle < 1050) { 
        isArmed = true; 
        Serial.println("✓ ARMED (fallback)");
      }
    } 
    else if (strcmp(buf, "DISARM") == 0) {
      isArmed = false; 
      stopMotors(); 
      Serial.println("✓ DISARMED (fallback)");
    }
    return;
  }

  const char* cmd = doc["cmd"];
  if (!cmd) {
    Serial.println("⚠️  Missing 'cmd' field in JSON");
    return;
  }

  Serial.print("📋 Command: ");
  Serial.println(cmd);

  // ✅ COMMANDE INIT - DOIT être envoyée EN PREMIER
  if (strcmp(cmd, "INIT") == 0) {
    isInitialized = true;
    throttle = 1000;
    roll = 1500;
    pitch = 1500;
    yaw = 1500;
    isArmed = false;
    Serial.println("✓ ESP32 INITIALIZED - Ready to accept commands");
    return;
  }

  // ✅ VÉRIFICATION CRUCIALE : Bloque tout avant INIT
  if (!isInitialized) {
    Serial.println("⚠️  Ignoring command: ESP32 not initialized.");
    Serial.println("     → Send {\"cmd\":\"INIT\"} first!");
    return;
  }

  if (strcmp(cmd, "CTRL") == 0) {
    // Vérifiez que les champs existent
    if (!doc.containsKey("t")) {
      Serial.println("❌ Missing 't' (throttle)");
      return;
    }
    
    throttle = constrain((int)doc["t"], 1000, 2000);
    roll     = constrain((int)doc["r"] | 1500, 1000, 2000);
    pitch    = constrain((int)doc["p"] | 1500, 1000, 2000);
    yaw      = constrain((int)doc["y"] | 1500, 1000, 2000);
    
    Serial.printf("  t:%d r:%d p:%d y:%d\n", throttle, roll, pitch, yaw);
  } 
  else if (strcmp(cmd, "ARM") == 0) {
    if (throttle < 1050) {
      isArmed = true;
      Serial.println("✓ ARMED");
    } else {
      Serial.println("❌ Cannot ARM: throttle not at minimum");
    }
  } 
  else if (strcmp(cmd, "DISARM") == 0) {
    isArmed = false;
    stopMotors();
    Serial.println("✓ DISARMED");
  }
  else if (strcmp(cmd, "TAKEOFF") == 0) {
    Serial.println("✓ TAKEOFF command received");
  }
  else if (strcmp(cmd, "LAND") == 0) {
    Serial.println("✓ LAND command received");
  }
  else if (strcmp(cmd, "PING") == 0) {
    // Keep-alive
    Serial.println("🔄 PING");
  }
  else {
    Serial.print("⚠️  Unknown command: ");
    Serial.println(cmd);
  }
}

void sendTelemetry() {
  // ✅ Vérifiez que nous avons un client
  if (!hasClient) {
    return;
  }

  DynamicJsonDocument doc(256);
  doc["bat"] = batteryPercent;
  doc["vbat"] = round(currentVoltage * 10.0) / 10.0;
  doc["alt"] = round(simulatedAltitude * 10.0) / 10.0;
  doc["spd"] = round(simulatedSpeed * 10.0) / 10.0;
  doc["tmp"] = 35.5;
  doc["hdg"] = round(simulatedHeading);
  doc["arm"] = isArmed ? 1 : 0;
  doc["init"] = isInitialized ? 1 : 0; // ✅ Signale à l'app l'état d'initialisation

  udp.beginPacket(remoteIP, remotePort);
  serializeJson(doc, udp);
  udp.endPacket();

  // Debug (optionnel)
  // Serial.print("📤 Telem sent: ");
  // serializeJson(doc, Serial);
  // Serial.println();
}

// ============================================================================
// CONTRÔLE MATÉRIEL
// ============================================================================
void readBattery() {
  static int avgIndex = 0;
  static int readings[10] = {0};
  static long total = 0;

  // Lissage moyenne mobile
  total -= readings[avgIndex];
  readings[avgIndex] = analogRead(BATTERY_PIN);
  total += readings[avgIndex];
  avgIndex = (avgIndex + 1) % 10;

  float avgADC = total / 10.0f;
  
  // V_pin = ADC * (3.3 / 4095)
  // V_bat = V_pin * Ratio
  currentVoltage = avgADC * (3.3f / 4095.0f) * VOLTAGE_DIVIDER_RATIO;

  // Conversion en % pour LiPo 3S (Vide ~10.5V, Plein ~12.6V)
  if (currentVoltage > 12.6) batteryPercent = 100;
  else if (currentVoltage < 10.5) batteryPercent = 0;
  else {
    batteryPercent = (int)((currentVoltage - 10.5f) / (12.6f - 10.5f) * 100.0f);
  }
}

void updateSimulatedTelemetry() {
  if (isArmed) {
    // Vitesse augmente si pitch/roll ne sont pas au neutre
    float pDiff = abs(pitch - 1500) / 500.0f;
    float rDiff = abs(roll - 1500) / 500.0f;
    float targetSpeed = (pDiff + rDiff) * 50.0f; // Max 50 km/h
    
    // Lissage
    simulatedSpeed += (targetSpeed - simulatedSpeed) * 0.05f;

    // Altitude monte si throttle > 1500, descend si < 1500
    float tDiff = (throttle - 1500) / 500.0f;
    simulatedAltitude += tDiff * 0.2f; // 0.2m par itération max
    if (simulatedAltitude < 0) simulatedAltitude = 0;

    // Cap tourne selon le yaw
    float yDiff = (yaw - 1500) / 500.0f;
    simulatedHeading += yDiff * 2.0f;
    if (simulatedHeading >= 360.0f) simulatedHeading -= 360.0f;
    if (simulatedHeading < 0) simulatedHeading += 360.0f;
  } else {
    // Décélération au sol
    simulatedSpeed *= 0.9f;
    if (simulatedAltitude > 0) simulatedAltitude *= 0.95f;
  }
}

void applyMotors() {
  if (!isArmed) { 
    stopMotors(); 
    return; 
  }

  // Si on est armé mais gaz à 0, ralenti moteur (Airmode léger)
  int baseT = throttle;
  if (baseT < 1050) baseT = 1050;

  // Mixage Quadcopter X
  // Moteur 0 (FL) : CW
  // Moteur 1 (FR) : CCW
  // Moteur 2 (RL) : CCW
  // Moteur 3 (RR) : CW
  
  // Note: Ce mixage manuel SANS PID (gyro) rend le drone indomptable en vrai vol.
  // En mode Direct (sans FC), ce code suppose que le drone est fixé sur un banc
  // de test. NE PAS VOLER AVEC CE MIXAGE SANS GYROSCOPE.

  int fl = baseT - (pitch - 1500) + (roll - 1500) - (yaw - 1500);
  int fr = baseT - (pitch - 1500) - (roll - 1500) + (yaw - 1500);
  int rl = baseT + (pitch - 1500) + (roll - 1500) + (yaw - 1500);
  int rr = baseT + (pitch - 1500) - (roll - 1500) - (yaw - 1500);

  esc[0].writeMicroseconds(constrain(fl, 1000, 2000));
  esc[1].writeMicroseconds(constrain(fr, 1000, 2000));
  esc[2].writeMicroseconds(constrain(rl, 1000, 2000));
  esc[3].writeMicroseconds(constrain(rr, 1000, 2000));
}

void stopMotors() {
  for (int i = 0; i < 4; i++) {
    esc[i].writeMicroseconds(1000);
  }
}
