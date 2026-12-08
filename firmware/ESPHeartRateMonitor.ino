#include <BLEDevice.h>
#include <BLEServer.h>
#include <BLEUtils.h>
#include <BLE2902.h>

#define ADC_PIN     0   
#define LOP_PIN     1   
#define LOM_PIN     2   

#define SERVICE_UUID        "4fa86970-43ac-11ed-b878-0242ac120002"
#define CHARACTERISTIC_UUID "beb5483e-36e1-4688-b7f5-ea07361b26a8"

BLECharacteristic *pCharacteristic;
bool deviceConnected = false;

const int WINDOW_SIZE = 8;
int rawBuffer[WINDOW_SIZE] = {0};
int bufferIndex = 0;
long bufferSum = 0;

float baseline = 0.0f;
bool baselineInitialized = false;

unsigned long lastBeatTime = 0;
unsigned long candidateTime = 0;
int candidatePeak = 0;
bool beatCountedThisCycle = false;
int currentBpm = 0;


const int MIN_PEAK_ABOVE_BASELINE = 110;      
const unsigned long REFRACTORY_MS = 320;      
const unsigned long HOLD_BEFORE_RESET_MS = 4500; 
const int MIN_VALID_BPM = 40;
const int MAX_VALID_BPM = 200;

class MyServerCallbacks : public BLEServerCallbacks {
  void onConnect(BLEServer* pServer) override {
    deviceConnected = true;
    Serial.println("Koneksi BLE Terhubung ke Android!");
  }

  void onDisconnect(BLEServer* pServer) override {
    deviceConnected = false;
    Serial.println("Koneksi BLE Terputus, Memulai ulang Advertising...");
    BLEDevice::startAdvertising();
  }
};

void sendBlePayload(int ecg, int bpmVal) {
  if (deviceConnected && pCharacteristic != nullptr) {
    String payload = String(ecg) + "," + String(bpmVal) + "\n";
    pCharacteristic->setValue(payload.c_str());
    pCharacteristic->notify();
  }
}

void resetBeatState() {
  currentBpm = 0;
  lastBeatTime = 0;
  candidateTime = 0;
  candidatePeak = 0;
  beatCountedThisCycle = false;
}

void setup() {
  Serial.begin(115200);
  pinMode(LOP_PIN, INPUT);
  pinMode(LOM_PIN, INPUT);
  pinMode(ADC_PIN, INPUT);

  BLEDevice::init("ECG_Monitor_C3");
  BLEServer *pServer = BLEDevice::createServer();
  pServer->setCallbacks(new MyServerCallbacks());

  BLEService *pService = pServer->createService(SERVICE_UUID);
  pCharacteristic = pService->createCharacteristic(
    CHARACTERISTIC_UUID,
    BLECharacteristic::PROPERTY_READ | BLECharacteristic::PROPERTY_NOTIFY
  );
  pCharacteristic->addDescriptor(new BLE2902());
  pService->start();

  BLEAdvertising *pAdvertising = BLEDevice::getAdvertising();
  pAdvertising->addServiceUUID(SERVICE_UUID);
  pAdvertising->setScanResponse(true);
  BLEDevice::startAdvertising();

  Serial.println("ESP32-C3 ECG Monitor (Dynamic BPM) Siap...");
}

void loop() {
  unsigned long now = millis();

  if (digitalRead(LOP_PIN) == HIGH || digitalRead(LOM_PIN) == HIGH) {
    resetBeatState();
    baselineInitialized = false;
    Serial.println("ECG:0,BPM:0");
    sendBlePayload(0, 0);
    delay(10);
    return;
  }

  int rawValue = analogRead(ADC_PIN);
  bufferSum -= rawBuffer[bufferIndex];
  rawBuffer[bufferIndex] = rawValue;
  bufferSum += rawBuffer[bufferIndex];
  bufferIndex = (bufferIndex + 1) % WINDOW_SIZE;
  int filtered = bufferSum / WINDOW_SIZE;

  if (!baselineInitialized) {
    baseline = (float)filtered;
    baselineInitialized = true;
  } else {
    float alpha = (filtered > baseline + MIN_PEAK_ABOVE_BASELINE) ? 0.004f : 0.025f;
    baseline = baseline * (1.0f - alpha) + filtered * alpha;
  }

  int diff = filtered - (int)baseline;

  if (lastBeatTime > 0 && (now - lastBeatTime > HOLD_BEFORE_RESET_MS)) {
    currentBpm = 0;
  }

  if (diff >= MIN_PEAK_ABOVE_BASELINE && !beatCountedThisCycle) {
    if (diff >= candidatePeak) {
      candidatePeak = diff;
      candidateTime = now;
    } else if (now - candidateTime >= 25) {
      if (lastBeatTime == 0 || (candidateTime - lastBeatTime >= REFRACTORY_MS)) {
        if (lastBeatTime > 0) {
          unsigned long rrMs = candidateTime - lastBeatTime;
          int instantBpm = 60000 / rrMs;
          if (instantBpm >= MIN_VALID_BPM && instantBpm <= MAX_VALID_BPM) {
            currentBpm = (currentBpm == 0)
              ? instantBpm
              : (int)(currentBpm * 0.65f + instantBpm * 0.35f);
          }
        }
        lastBeatTime = candidateTime;
        beatCountedThisCycle = true;
      }
      candidatePeak = 0;
    }
  }

  if (diff < (MIN_PEAK_ABOVE_BASELINE / 3)) {
    beatCountedThisCycle = false;
    candidatePeak = 0;
  }

  Serial.print("ECG:");
  Serial.print(filtered);
  Serial.print(",BPM:");
  Serial.println(currentBpm);

  sendBlePayload(filtered, currentBpm);

  delay(10); 
}
