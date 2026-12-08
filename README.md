# Ouranos

Appli Android personnelle et multifonction. Chaque fonction est un module affiché en tuile sur l'écran d'accueil.

Modules prévus :
- **Flashcards** : fiches recto/verso, espacement des révisions choisi à la main, cartes dans des notifications silencieuses.
- **Coffres** : gestionnaire de mots de passe, autant de coffres que voulu, chacun avec son mot de passe (voir plus bas).

## Sécurité des coffres

- Chaque coffre a sa propre clé aléatoire (AES-256-GCM). Elle est chiffrée par une clé dérivée du mot de passe du coffre avec **Argon2id** (64 Mio, 3 passes), et éventuellement par une **clé de récupération** de 160 bits.
- Le fichier est chiffré une seconde fois avec une clé créée dans le **Keystore Android** (puce StrongBox si le téléphone en a une) : elle ne sort jamais du téléphone, donc un fichier copié ailleurs ne peut pas être attaqué par force brute sur un ordinateur.
- Toute modification du fichier est détectée. Après 3 essais ratés, une attente croissante est imposée (jusqu'à 15 min).
- Verrouillage dès qu'on quitte le module, que l'appli passe en arrière-plan ou après 3 min sans toucher l'écran ; la clé est alors effacée de la mémoire.
- Captures d'écran bloquées et contenu masqué dans les apps récentes pendant que le module est ouvert. Copie dans le presse-papiers marquée « sensible » et effacée après 30 s.
- **Exporter** donne un fichier protégé seulement par le mot de passe du coffre : c'est la sauvegarde, et le moyen de changer de téléphone. Les coffres ne partent ni dans la sauvegarde Google ni dans le transfert vers un nouveau téléphone.
- Import des fichiers `coffre.vault` du gestionnaire Python (formats 1, 2 et 3).

## Installer l'appli

Chaque envoi sur `main` compile l'appli. Le fichier **ouranos.apk** est publié dans la page [Releases](../../releases/latest) : ouvre-la depuis le téléphone, télécharge l'APK et installe-le (autorise l'installation depuis le navigateur si Android le demande).
