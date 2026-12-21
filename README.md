# SecureWifi
Mobile Application for Automated Security Testing of Wireless Access Points

## Credits
This project is a modified version of [SecureWifi](https://github.com/MaverickBattler/SecureWifi) by [MaverickBattler](https://github.com/MaverickBattler). The original repository contains no license file; all credit for the original application, design and base code belongs to its author. Root support for Android 10+, Android 7 minimum, scan/location fixes and the selectable check speed were added by [NRXQuantum](https://github.com/NRXQuantum).

## Short overview
The application is designed to check the password security of wireless access points by sequentially connecting to them with sets of passwords. Sets of passwords may consist of fixed and dynamic part. Dynamic part consists of passwords generated from the info given by the user. The application also saves statistics about connection attempts. In addition, the application allows a specialist to scan nearby Wi-Fi points and get information about their capabilities. 
The application is divided into 4 menu items, each of which is responsible for its functionality.

## Functionality
The developed application allows an information security specialist to:
* Scan Wi-Fi points nearby and view their list;
* View the properties of each scanned point, such as WPS support, security protocol used, etc.;
* For each of the properties of the scanned points, view their short description and the known vulnerabilities associated with them;
* Carry out attacks on one or more wireless access points by guessing passwords for them from one or more lists. Every Check retries all passwords from the selected lists (one password at a time) even if an earlier run was interrupted or already attempted them;
* Use to attack password lists predefined in the application, which are various lists of the most popular passwords;
* Set your own password lists, consisting of a fixed list and dynamic passwords generated from user-specified information;
* Import fixed passwords from a local `.txt` file (one password per line) using the **Import from .txt file** button in the Fixed list tab of any custom list;
* Choose password check speed: Slow (reliable, ~10/min), Normal (~20/min, default), Fast (~40/min), Maximum (~60/min), or Custom where you type the number of passwords per minute (1–120) from the **Speed** menu on the Check screen;
* Set the number of dynamically generated passwords, information about people, places and keywords, that is, the data that could be used when setting a password for a point;
* View information about the ongoing attack both in the application itself and in the notification that appears during the attack;
* At any time view information about previous attacks, including the number of passwords tried, a list of such passwords, and whether the correct password for the point was found.

## Requirements to run the application
For the application to work properly, the user must allow the application to access the device's precise location data (and Nearby Wi-Fi devices permission on Android 13+), which is necessary to scan nearby wireless access points. On **Android 7–12**, **Location (GPS)** must also be switched on in the system settings — otherwise Android returns an empty Wi-Fi scan list. The app checks this and offers to open the location settings. Lowest supported version is **Android 7.0 (API 24)**. Application performs connection attempts directly on **Android 7-9**. On **Android 10 and newer**, the device must have **Root** (Magisk, KernelSU or SuperSU) — the application requests root access automatically when the security check starts and uses `cmd wifi` (Android 11+) or `wpa_cli` (Android 10) to try passwords.

## Demo

App supports English and Russian languages, light and dark themes.

### Performing the attack (security check)

<img src="https://github.com/MaverickBattler/SecureWifi/assets/73700612/fc783c4d-812d-41f2-ac5c-c64ec9a241f4" height="800">

### Scanning Wi-Fi nearby

<img src="https://github.com/MaverickBattler/SecureWifi/assets/73700612/08e36de6-b1ee-4165-aae9-8970392d1c87" height="800">

### Creating custom passwords lists

<img src="https://github.com/MaverickBattler/SecureWifi/assets/73700612/7a8509b3-ab1c-4189-9db0-ff26806190e3" height="800">

## Application screens diagram

<img src="https://github.com/MaverickBattler/SecureWifi/assets/73700612/934ef01b-7ec3-4791-acbc-79aa66072d19" height="600" width="820">
