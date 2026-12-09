# BNBU-FloorSense Dataset Description

## Collection and evaluation

BNBU-FloorSense uses Android recordings from floors 2 through 6 of building T8. At stationary points, the collector recorded the floor and location labels and collected repeated Wi-Fi scans. On corridor walks, the collector marked checkpoints while recording. During stair and elevator trips, the collector recorded the start and destination floors and marked movement and floor-passage events. Wi-Fi, BLE, cellular and phone sensor streams were recorded in the same session.

In the full project, the team trained the Wi-Fi fingerprint model on the training data and used a separate validation set to set model and fusion parameters. The Wi-Fi model matches access-point fingerprints by BSSID and RSSI. The final D3 static benchmark scored the frozen model at 70 test points, using the last valid update within the first 30 seconds of a cold start at each point. The dynamic blind test comprised six stair runs and six elevator runs. The team compared Wi-Fi-only and sensor-fused floor estimates against the marked floor and transition times, both across each run and after arrival.

## Sessions in this archive

This archive contains four complete recordings selected to illustrate the different collection modes. It covers all five floors across the four sessions. The complete training, validation and test sets are needed to reproduce the reported benchmark results. The access-point aliases in this archive do not match the original model's feature keys.

| Session | Scenario | Floor(s) | Source subset | Duration (s) | Wi-Fi rows | BLE rows | Cell rows | Sensor rows |
|---|---|---|---|---:|---:|---:|---:|---:|
| S01_static | Stationary recording | 3F | D3 static test | 42.2 | 843 | 7,367 | 21 | 16,866 |
| S02_corridor | Same-floor corridor walk | 4F | Supplementary corridor recordings | 96.4 | 3,182 | 7,233 | 48 | 68,118 |
| S03_stairs | Stair ascent | 4F to 5F | Dynamic blind test | 58.1 | 1,260 | 76 | 39 | 42,095 |
| S04_elevator | Elevator ascent | 2F to 6F | Dynamic blind test | 72.3 | 1,603 | 66 | 57 | 51,095 |

Wi-Fi rows are access-point observations. Group records by `scan_id` within a session to reconstruct scans. The `fresh` field indicates whether the scan was marked fresh by the collector.

## Files and alignment

| File | Contents |
|---|---|
| `meta.json` | Session status, duration, capture statistics and ground-truth labels. `labels.floor` is the stationary or starting floor. Transition sessions also include `labels.to_floor` and `labels.method`. |
| `wifi.csv` | Scan ID, access-point alias in `bssid`, RSSI (dBm), frequency (MHz) and scan quality fields. |
| `ble.csv` | BLE address alias, RSSI, transmit power and other packet fields. |
| `cell.csv` | Radio technology, pseudonymous area and cell IDs where available, and signal measurements such as dBm and RSRP. |
| `sensors.csv`, `sensors.json` | Sensor events and sensor capabilities. `v0` through `v5` contain the reported values for the given sensor. Accelerometer and gyroscope readings support motion analysis. |
| `events.csv` | Session markers, corridor checkpoint markers and, for cross-floor trips, movement and floor-passage markers. |
| `node_visits.csv`, `node_marks.csv`, `route_snapshot.json` | Corridor data for S02. These files preserve eight marked checkpoints, their order and available route fields. Empty coordinates indicate coordinates that were unavailable. |

Use `t_elapsed_ms` within a session to align wireless records and event or node markers. Convert sensor `t_ns` to milliseconds by dividing by 1,000,000. Both use the same session-relative origin. `t_wall_ms` is a synthetic UTC timestamp in milliseconds. Clock offsets between different sessions have no collection-time meaning. For S02, follow `node_index` and match checkpoints by `mark_id` between the visit and event records.

## Privacy processing

The project anonymizer replaces Wi-Fi BSSIDs, BLE addresses and cellular area and cell IDs with HMAC-SHA256 aliases. The same raw identifier maps to the same alias within this archive. The key is not distributed. SSIDs, iBeacon identifiers and cellular network, physical cell and channel codes are blanked. The export strips collector codes, free-text notes, phone identifiers and sensor hardware names and vendors. Session IDs and timestamps are replaced consistently across files. The building, floor, point and route labels are retained to explain collection and evaluation.
