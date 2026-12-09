# Dataset Description — BNBU-FloorSense

This document describes the data collected for BNBU-FloorSense, how the records are organized, and how the reported results are obtained. All data were collected inside the T8 building across five consecutive floors, 2F to 6F. No wireless transmitters were self-deployed and no barometer data were used.

## 1. Directory Layout

The archived data under `02_data/` are organized into the following groups. The folder names below are the English names used in this submission.

| Directory | Contents | Role |
|---|---|---|
| `Train/` | `static_train.zip` and `dynamic_train.zip` | Training the Wi-Fi classifier and the motion detector |
| `Validation/` | `static_validation` and `dynamic_validation` | Model selection and temporal checks |
| `Test_Static_D3/` | `2-4F_24053PY09C` and `5-6F_V2068A` | Independent static floor and zone evaluation |
| `Test_Dynamic_1116/` | 12 dynamic stair/elevator sessions | Development set used to identify problems |
| `Test_Dynamic_1117_Blind/` | `sessions/` and `routes.json` | Dynamic blind test with parameters fixed in advance |
| `Corridor_Walk_P1_1112/` | 11 corridor walking sessions | False-transition check |

## 2. Session Structure

Each session is one folder named with a timestamp, building, floor, mode, and collector code, for example `20261116-195852_T8_F2_transition_to3-stairs_P1`. A session contains the following files:

| File | Contents |
|---|---|
| `meta.json` | Session metadata, labels, device information, environment state, and summary statistics |
| `wifi.csv` | One row per access point observed in each Wi-Fi scan |
| `ble.csv` | Bluetooth Low Energy advertisements |
| `cell.csv` | Cellular (LTE) measurements |
| `sensors.csv` | Accelerometer, gyroscope, gravity and magnetometer samples |
| `sensors.json` | Sensor availability and range information |
| `events.csv` | Marked events such as `session_start`, `move_start`, and `move_end` |

## 3. File Schemas

### 3.1 `wifi.csv`

`scan_id, t_wall_ms, t_elapsed_ms, fresh, n_ap, bssid, ssid, rssi, freq_mhz, channel_width, wifi_standard, age_ms, results_updated`

- `bssid` is the access-point identifier and `rssi` is the received signal strength in dBm.
- `fresh` and `results_updated` indicate a genuine new scan; cached results are excluded from the model.
- `age_ms` records how old a returned result is. Scans older than 15 seconds are treated as expired.

### 3.2 `sensors.csv`

`t_ns, sensor, v0, v1, v2, v3, v4, v5, accuracy`

The `sensor` field identifies the stream (`acc`, `gyro`, `gravity`, `mag`, and related uncalibrated streams), and `v0`–`v5` hold the axis values.

### 3.3 `ble.csv`

`t_wall_ms, t_elapsed_ms, address, rssi, tx_power, connectable, ibeacon_uuid, ibeacon_major, ibeacon_minor, ibeacon_tx`

### 3.4 `cell.csv`

`sample_id, t_wall_ms, t_elapsed_ms, type, registered, mcc, mnc, area, cid, pci, arfcn, dbm, rsrp, rsrq, sinr, level`

### 3.5 `events.csv`

`t_wall_ms, t_elapsed_ms, event, value`

The `move_start` and `move_end` events define the motion interval; scans inside this interval are not scored.

## 4. Feature Construction

The deployed random forest uses a fixed vocabulary of **934 access points** built from training data only. For each scan:

- readings are aligned by BSSID;
- RSSI is clipped to the range **[-100, -20] dBm**;
- repeated readings of the same BSSID are reduced to the median;
- vocabulary members not observed are filled with **-100 dBm**;
- BSSIDs outside the training vocabulary are ignored.

A real-time update is accepted only when at least **15 known access points** are recognized and the floor vote score is at least **0.50**. Otherwise the application retains the previous floor and clears the zone.

## 5. Data Splits and Collection Conditions

- The static D3 evaluation contains **70 independent cold-start positions**: 52 positions on floors 2F–4F recorded with phone model 24053PY09C, and 18 positions on floors 5F–6F recorded with model V2068A.
- The 17 November dynamic blind test contains **12 journeys**, six by stairs and six by elevator, covering **284 scans**, of which **172** occur after arrival.
- Two collectors (P1 and P2) and two phone models appear in the archive. Static training and validation record four orientations: north, east, south, and west; the D3 test uses the north orientation.
- Collection spans four dates and includes both morning and evening sessions. Test positions are never included in training or validation.

## 6. Anonymization

Raw records contain device addresses and are retained for internal use only. Before external submission, the data are processed with `tools/anonymize_dataset.py`, which:

- replaces BSSID, BLE, and cellular identifiers with consistent keyed-hash values;
- clears SSIDs and iBeacon identifiers;
- pseudonymizes collector names;
- shifts absolute timestamps while preserving relative timing.

The same key maps an identifier to the same anonymized value, so the anonymized data can still be used to train and evaluate the model. The key is kept private and is not included in the submission.

## 7. Reproducibility

The Android application code replays the archived sessions and compares the Wi-Fi-only and the sensor-fusion outputs. The static D3 replay reproduces the reference scan events, and the dynamic replay uses the same fixed parameters and the same rule that scans during motion are not scored. A screen showing no floor is counted as an incorrect prediction.
