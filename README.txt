Rarity FX - Fabric 1.21.11 (client only, needs Fabric API)

55 animation styles (5 base + 50 item-category styles). Plays only when you PICK UP an item
(inventory count goes up with no menu open and a dropped item of that type was within ~4 blocks).

Commands:
  /rarityfx styles       list all styles with numbers
  /rarityfx style <n>    preview style n with the item in your hand (diamond if empty)
  /rarityfx which        show which style your held item gets
  /rarityfx toggle       animations on/off
  /rarityfx sound        sounds on/off

Rules live in RarityFxClient.java (static block, first match wins). Add your own with reg(...).
Build: GitHub Actions workflow or `gradle build` (JDK 21, Gradle 9.x). Jar: build/libs/rarityfx-1.0.0.jar
