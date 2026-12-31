# <img src="https://github.com/terrakok/kmm-awesome/raw/master/img/icon.svg" width="30"/> CineTracker: Shows & Movies (KMP - Compose Multiplatform)
[![Compose Multiplatform](https://img.shields.io/badge/Compose%20Multiplatform-v1.6.10-green)](https://www.jetbrains.com/lp/compose-multiplatform/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.0-purple.svg?style=flat&logo=kotlin)](https://kotlinlang.org)
![badge-Android](https://img.shields.io/badge/Platform-Android-brightgreen)
![badge-iOS](https://img.shields.io/badge/Platform-iOS-lightgray)

## About
CineTracker is a movie & show tracker built with Compose Multiplatform.
Integrated with [The Movie DB](https://developer.themoviedb.org/docs/getting-started), users can search and explore different types of Movies and Shows, and create custom lists to manage their watchlist and history.

## Platforms available
* Android  [![badge-playStore](https://img.shields.io/badge/Download%20at-Google%20Play-green)](https://play.google.com/store/apps/details?id=gustavo.projects.restapi&utm_source=github_kmp)
* iOS ![badge-appStore](https://img.shields.io/badge/Soon%20available%20at-App%20Store-blue)

## 🛠 Built With
* [Compose Multiplatform](https://www.jetbrains.com/help/kotlin-multiplatform-dev/get-started.html) - Utilizes Compose Multiplatform for a unified UI development across Android and iOS.
* [Navigation Compose](https://developer.android.com/develop/ui/compose/navigation) - Intuitive and scalable navigation handling
* [Room](https://developer.android.com/kotlin/multiplatform/room) - Flexible local database management
* [Ktor](https://ktor.io/docs/client-create-multiplatform-application.html) - Includes a multiplatform asynchronous robust networking.
* [Coil](https://coil-kt.github.io/coil/upgrading_to_coil3/) - Image loading and caching
* [Koin](https://insert-koin.io/docs/reference/koin-mp/kmp/) - Lightweight and pragmatic dependency injection
* [Firebase Kotlin SDK (GitLive)](https://github.com/GitLiveApp/firebase-kotlin-sdk) - Analytics and crash reporting
* [Multiplatform paging](https://github.com/cashapp/multiplatform-paging) - Efficient data pagination across Android and iOS
* [Build Konfig](https://github.com/yshrsmz/BuildKonfig) - BuildConfig for KMP to read values from local properties
* [Compottie](https://github.com/alexzhirkevich/compottie) - Lottie animations for Compose Multiplatform


## 🎨 Screenshots <img alt="Android" width="30px" src="https://github.com/devicons/devicon/blob/master/icons/android/android-original.svg"/> <img alt="Apple" width="30px" src="https://github.com/devicons/devicon/blob/master/icons/apple/apple-original.svg"/>

https://github.com/user-attachments/assets/bb2f0bfe-0705-4df3-a0cb-222fdd794395

https://github.com/user-attachments/assets/08c017ed-bd7b-46e0-ac39-405c0b569c22


<img src="https://github.com/gustavopeq/CineTracker-KMP/assets/7833709/644d012b-0f20-41ad-9d5e-3a5d2e1a4a55" alt="home_ss" width="500px">
<img src="https://github.com/gustavopeq/CineTracker-KMP/assets/7833709/9c0e6c69-f6d9-4abf-af2d-9fe3d566ec2f" alt="browse_ss" width="500px">
<img src="https://github.com/gustavopeq/CineTracker-KMP/assets/7833709/02cc6081-3df7-4521-a21f-2a28fa7dda8e" alt="watchlist_ss" width="500px">
<img src="https://github.com/gustavopeq/CineTracker-KMP/assets/7833709/1d9415da-ee04-4d24-9c47-0f3cfd6c590a" alt="details_ss" width="500px">
<img src="https://github.com/gustavopeq/CineTracker-KMP/assets/7833709/2fd161fb-be85-4066-af8f-66474edca167" alt="search_ss" width="500px">
<img src="https://github.com/gustavopeq/CineTracker-KMP/assets/7833709/45853581-5a66-4a76-b2f7-d271e9c05c0f" alt="new_list_ss" width="500px">

## 🔧 How to run
* Create an account and generate a new API_KEY at [The Movie DB](https://developer.themoviedb.org/docs/getting-started)
* Checkout the project and add the api_key in the local.properties: `API_KEY=${your_key}`
* Sign-in and cloud backup also need `SUPABASE_URL` and `SUPABASE_ANON_KEY` there (Google sign-in: `GOOGLE_WEB_CLIENT_ID`, `GOOGLE_IOS_CLIENT_ID`). Release builds and Xcode builds stop without the Supabase two.



Developed by Gustavo Pequeno [![Linkedin](https://img.shields.io/badge/-linkedin-blue?logo=linkedin)](https://www.linkedin.com/in/gustavopequeno/)



