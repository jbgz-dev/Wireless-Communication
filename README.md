# BNBU-FloorSense

BNBU-FloorSense is an Android application for indoor floor and zone localization, developed for the COMP4213 Wireless Communications and Mobile Computing final project. Inside the T8 building, the application identifies which of five consecutive floors (2F–6F) the user is on and estimates one of three zones (West, Middle, East).

The system uses ambient Wi-Fi access points as the primary signal and fuses them with accelerometer and gyroscope measurements. No wireless transmitters are self-deployed and no barometer is used.

## Repository Structure

| Path | Contents |
|---|---|
| `Source/` | Complete Android source code and developer documentation |
| `Sample_Data/` | Anonymized sample sessions covering static, corridor, stairs and elevator scenarios |
| `Dataset_Description.md` | Description of the dataset, feature construction and anonymization |
| `BNBU_FloorSense_Report.docx` | Full summary report, including evaluation and team contributions |
| `FloorSense_Slides.pptx` | Presentation slides |
| `FloorSense_Demo.mp4` | Short demonstration video |

## How It Works

- A random forest classifier uses a fixed vocabulary of access points built from training data. RSSI is clipped to [-100, -20] dBm and missing access points are filled with -100 dBm.
- A real-time update is accepted only when enough known access points are recognized and the floor vote score passes a threshold; otherwise the previous floor is retained.
- The motion detector uses the accelerometer and gyroscope to recognize stair and elevator transitions and updates the floor after a vertical change.
- Sensor fusion improves the floor accuracy over a Wi-Fi-only baseline, as reported in the summary report.

## Privacy

The application holds no Internet permission and performs all computation on the device. All identifiers in this repository, including access-point addresses, have been replaced with consistent keyed-hash values. The original data and the anonymization key are kept private.
