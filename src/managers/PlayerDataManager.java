package managers;

import accounts.PlayerAcc;
import characters.Hero;
import items.Item;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.LinkedList;

/**
 * Manages player accounts and persists progress (currencies, heroes, items, equipment).
 * Adheres strictly to DSA constraints using LinkedList collections.
 */
public class PlayerDataManager implements DataPersistence<PlayerAcc> {
    private static final String CSV_FILE_PATH        = "data/player/players.csv";
    private static final String INVENTORY_CSV_PATH   = "data/player/player_inventory.csv";
    private static final String HEROES_CSV_PATH      = "data/player/player_heroes.csv";
    private static final String STATISTICS_CSV_PATH  = "data/player/player_statistics.csv";
    private static final String ACHIEVEMENTS_CSV_PATH= AchievementManager.ACHIEVEMENTS_CSV_PATH;

    private final LinkedList<PlayerAcc> playerList = new LinkedList<>();
    private final AchievementManager achievementManager = new AchievementManager();

    private CharacterDataManager charData;
    private ItemDataManager itemData;

    public PlayerDataManager() {
        this(null, null);
    }

    public PlayerDataManager(CharacterDataManager charData, ItemDataManager itemData) {
        this.charData = charData;
        this.itemData = itemData;
        loadAllData();
    }

    public void setManagers(CharacterDataManager charData, ItemDataManager itemData) {
        this.charData = charData;
        this.itemData = itemData;
        loadPlayerInventoriesFromCsv();
        loadPlayerHeroesFromCsv();
        loadPlayerStatisticsFromCsv();
        achievementManager.loadAchievementsFromCsv(ACHIEVEMENTS_CSV_PATH);
        for (PlayerAcc p : playerList) {
            p.syncCounters();
            achievementManager.checkAndUnlockAchievements(p);
        }
    }

    public AchievementManager getAchievementManager() {
        return achievementManager;
    }

    @Override
    public void load() {
        loadAllData();
    }

    @Override
    public void save() {
        saveAllPlayersToCsv();
    }

    @Override
    public LinkedList<PlayerAcc> getAll() {
        return getPlayerList();
    }

    public LinkedList<PlayerAcc> getPlayerList() {
        return playerList;
    }

    public void loadAllData() {
        loadPlayersFromCsv();
        loadPlayerInventoriesFromCsv();
        loadPlayerHeroesFromCsv();
        loadPlayerStatisticsFromCsv();
        achievementManager.loadAchievementsFromCsv(ACHIEVEMENTS_CSV_PATH);
        for (PlayerAcc p : playerList) {
            p.syncCounters();
            achievementManager.checkAndUnlockAchievements(p);
        }
    }

    public void loadPlayersFromCsv() {
        playerList.clear();
        File file = new File(CSV_FILE_PATH);

        if (!file.exists()) {
            return;
        }

        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line;
            boolean isFirstLine = true;

            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) {
                    continue;
                }

                // Skip header if present
                if (isFirstLine && line.toLowerCase().startsWith("username,password")) {
                    isFirstLine = false;
                    continue;
                }
                isFirstLine = false;

                String[] parts = line.split(",", -1);
                if (parts.length >= 2) {
                    String username = parts[0].trim();
                    String password = parts[1].trim();
                    int coins = parts.length > 2 ? parseIntOrDefault(parts[2].trim(), 500) : 500;
                    int shards = parts.length > 3 ? parseIntOrDefault(parts[3].trim(), 10) : 10;
                    int heroesCollected = parts.length > 4 ? parseIntOrDefault(parts[4].trim(), 0) : 0;
                    int itemsOwned = parts.length > 5 ? parseIntOrDefault(parts[5].trim(), 0) : 0;
                    boolean isBanned = parts.length > 6 && Boolean.parseBoolean(parts[6].trim());
                    playerList.add(new PlayerAcc(username, password, coins, shards, heroesCollected, itemsOwned, isBanned));
                }
            }
        } catch (IOException e) {
            System.err.println("Error reading CSV file: " + e.getMessage());
        }
    }

    public void loadPlayerInventoriesFromCsv() {
        if (itemData == null) return;
        File file = new File(INVENTORY_CSV_PATH);
        if (!file.exists()) return;

        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line;
            boolean isFirstLine = true;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                if (isFirstLine && line.toLowerCase().startsWith("username,item_id")) {
                    isFirstLine = false;
                    continue;
                }
                isFirstLine = false;

                String[] parts = line.split(",", -1);
                if (parts.length >= 2) {
                    String username = parts[0].trim();
                    String itemId = parts[1].trim();
                    PlayerAcc player = getPlayer(username);
                    if (player != null) {
                        Item item = itemData.createNewItemInstance(itemId);
                        if (item != null) {
                            player.addItem(item);
                        }
                    }
                }
            }
        } catch (IOException e) {
            System.err.println("Error reading player inventory CSV: " + e.getMessage());
        }
    }

    public void loadPlayerHeroesFromCsv() {
        if (charData == null) return;
        File file = new File(HEROES_CSV_PATH);
        if (!file.exists()) return;

        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line;
            boolean isFirstLine = true;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                if (isFirstLine && line.toLowerCase().startsWith("username,hero_id")) {
                    isFirstLine = false;
                    continue;
                }
                isFirstLine = false;

                // username,hero_id,weapon_id,helmet_id,chest_id,leggings_id,accessory_id
                String[] parts = line.split(",", -1);
                if (parts.length >= 2) {
                    String username = parts[0].trim();
                    String heroId = parts[1].trim();
                    PlayerAcc player = getPlayer(username);
                    if (player != null) {
                        Hero hero = charData.createNewHeroInstance(heroId);
                        if (hero != null) {
                            if (itemData != null) {
                                if (parts.length > 2 && !isNoneOrEmpty(parts[2])) {
                                    Item w = itemData.createNewItemInstance(parts[2].trim());
                                    if (w != null) hero.equip(w);
                                }
                                if (parts.length > 3 && !isNoneOrEmpty(parts[3])) {
                                    Item h = itemData.createNewItemInstance(parts[3].trim());
                                    if (h != null) hero.equip(h);
                                }
                                if (parts.length > 4 && !isNoneOrEmpty(parts[4])) {
                                    Item c = itemData.createNewItemInstance(parts[4].trim());
                                    if (c != null) hero.equip(c);
                                }
                                if (parts.length > 5 && !isNoneOrEmpty(parts[5])) {
                                    Item l = itemData.createNewItemInstance(parts[5].trim());
                                    if (l != null) hero.equip(l);
                                }
                                if (parts.length > 6 && !isNoneOrEmpty(parts[6])) {
                                    Item a = itemData.createNewItemInstance(parts[6].trim());
                                    if (a != null) hero.equip(a);
                                }
                            }
                            player.addHero(hero);
                        }
                    }
                }
            }
        } catch (IOException e) {
            System.err.println("Error reading player heroes CSV: " + e.getMessage());
        }
    }

    public boolean isUsernameTaken(String username) {
        for (PlayerAcc player : playerList) {
            if (player.getUsername().equalsIgnoreCase(username)) {
                return true;
            }
        }
        return false;
    }

    public boolean registerPlayer(String username, String password) {
        if (isUsernameTaken(username)) {
            return false;
        }

        PlayerAcc newPlayer = new PlayerAcc(username, password);
        newPlayer.getStats().recordCoinsEarned(500);
        newPlayer.getStats().recordShardsEarned(10);
        playerList.add(newPlayer);
        saveAllPlayersToCsv();
        return true;
    }

    public boolean authenticate(String username, String password) {
        for (PlayerAcc player : playerList) {
            if (player.getUsername().equals(username) && player.getPassword().equals(password)) {
                return true;
            }
        }
        return false;
    }

    public boolean loginPlayer(String username, String password) {
        return authenticate(username, password);
    }

    public PlayerAcc getPlayer(String username) {
        if (username == null) return null;
        for (PlayerAcc player : playerList) {
            if (player.getUsername().equalsIgnoreCase(username)) {
                return player;
            }
        }
        return null;
    }

    /** Case-sensitive player lookup — used for login. */
    public PlayerAcc getPlayerExact(String username) {
        if (username == null) return null;
        for (PlayerAcc player : playerList) {
            if (player.getUsername().equals(username)) {
                return player;
            }
        }
        return null;
    }

    public void saveAllPlayersToCsv() {
        savePlayersFile();
        savePlayerInventoriesFile();
        savePlayerHeroesFile();
        savePlayerStatisticsFile();
        achievementManager.saveAchievementsToCsv(ACHIEVEMENTS_CSV_PATH);
    }

    public boolean deletePlayer(String username) {
        if (username == null) return false;
        PlayerAcc target = getPlayer(username);
        if (target != null) {
            playerList.remove(target);
            achievementManager.removePlayer(username);
            saveAllPlayersToCsv();
            return true;
        }
        return false;
    }

    private void savePlayersFile() {
        File file = new File(CSV_FILE_PATH);
        ensureParentDir(file);

        try (BufferedWriter writer = new BufferedWriter(new FileWriter(file, false))) {
            writer.write("username,password,coins,shards,heroesCollected,itemsOwned,isBanned");
            writer.newLine();
            for (PlayerAcc player : playerList) {
                player.syncCounters();
                writer.write(player.getUsername() + "," +
                             player.getPassword() + "," +
                             player.getCoins() + "," +
                             player.getShards() + "," +
                             player.getHeroesCollected() + "," +
                             player.getItemsOwned() + "," +
                             player.isBanned());
                writer.newLine();
            }
        } catch (IOException e) {
            System.err.println("Error saving players to CSV: " + e.getMessage());
        }
    }

    private void savePlayerInventoriesFile() {
        File file = new File(INVENTORY_CSV_PATH);
        ensureParentDir(file);

        try (BufferedWriter writer = new BufferedWriter(new FileWriter(file, false))) {
            writer.write("username,item_id");
            writer.newLine();
            for (PlayerAcc player : playerList) {
                for (Item item : player.getInventory()) {
                    writer.write(player.getUsername() + "," + item.getId());
                    writer.newLine();
                }
            }
        } catch (IOException e) {
            System.err.println("Error saving player inventories to CSV: " + e.getMessage());
        }
    }

    private void savePlayerHeroesFile() {
        File file = new File(HEROES_CSV_PATH);
        ensureParentDir(file);

        try (BufferedWriter writer = new BufferedWriter(new FileWriter(file, false))) {
            writer.write("username,hero_id,weapon_id,helmet_id,chest_id,leggings_id,accessory_id");
            writer.newLine();
            for (PlayerAcc player : playerList) {
                for (Hero hero : player.getRoster()) {
                    String weaponId = hero.getEquippedWeapon() != null ? hero.getEquippedWeapon().getId() : "none";
                    String helmetId = hero.getEquippedArmor(Hero.SLOT_HELMET) != null ? hero.getEquippedArmor(Hero.SLOT_HELMET).getId() : "none";
                    String chestId = hero.getEquippedArmor(Hero.SLOT_CHEST) != null ? hero.getEquippedArmor(Hero.SLOT_CHEST).getId() : "none";
                    String leggingsId = hero.getEquippedArmor(Hero.SLOT_LEGGINGS) != null ? hero.getEquippedArmor(Hero.SLOT_LEGGINGS).getId() : "none";
                    String accessoryId = hero.getEquippedAccessory() != null ? hero.getEquippedAccessory().getId() : "none";

                    writer.write(player.getUsername() + "," +
                                 hero.getId() + "," +
                                 weaponId + "," +
                                 helmetId + "," +
                                 chestId + "," +
                                 leggingsId + "," +
                                 accessoryId);
                    writer.newLine();
                }
            }
        } catch (IOException e) {
            System.err.println("Error saving player heroes to CSV: " + e.getMessage());
        }
    }

    public void loadPlayerStatisticsFromCsv() {
        File file = new File(STATISTICS_CSV_PATH);
        if (!file.exists()) return;

        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line;
            boolean isFirstLine = true;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                if (isFirstLine && line.toLowerCase().startsWith("username,cratesopened")) {
                    isFirstLine = false;
                    continue;
                }
                isFirstLine = false;

                String[] parts = line.split(",", -1);
                if (parts.length >= 2) {
                    String username = parts[0].trim();
                    PlayerAcc player = getPlayer(username);
                    if (player != null) {
                        int crates = parts.length > 1 ? parseIntOrDefault(parts[1], 0) : 0;
                        int summons = parts.length > 2 ? parseIntOrDefault(parts[2], 0) : 0;
                        int items = parts.length > 3 ? parseIntOrDefault(parts[3], 0) : 0;
                        int coinsEarned = parts.length > 4 ? parseIntOrDefault(parts[4], 0) : 0;
                        int coinsSpent = parts.length > 5 ? parseIntOrDefault(parts[5], 0) : 0;
                        int shardsEarned = parts.length > 6 ? parseIntOrDefault(parts[6], 0) : 0;
                        int shardsSpent = parts.length > 7 ? parseIntOrDefault(parts[7], 0) : 0;
                        int wooden = parts.length > 8 ? parseIntOrDefault(parts[8], 0) : 0;
                        int silver = parts.length > 9 ? parseIntOrDefault(parts[9], 0) : 0;
                        int gold = parts.length > 10 ? parseIntOrDefault(parts[10], 0) : 0;
                        int diamond = parts.length > 11 ? parseIntOrDefault(parts[11], 0) : 0;
                        int rarity = parts.length > 12 ? parseIntOrDefault(parts[12], 0) : 0;
                        int equipped = parts.length > 13 ? parseIntOrDefault(parts[13], 0) : 0;
                        int potions = parts.length > 14 ? parseIntOrDefault(parts[14], 0) : 0;
                        int weaponsSwapped = parts.length > 15 ? parseIntOrDefault(parts[15], 0) : 0;
                        boolean legChar = parts.length > 16 && Boolean.parseBoolean(parts[16]);
                        boolean iriChar = parts.length > 17 && Boolean.parseBoolean(parts[17]);
                        boolean iriCharNoPity = parts.length > 18 && Boolean.parseBoolean(parts[18]);
                        boolean legWep = parts.length > 19 && Boolean.parseBoolean(parts[19]);
                        boolean iriWep = parts.length > 20 && Boolean.parseBoolean(parts[20]);
                        String consumedPotionsStr = parts.length > 21 ? parts[21] : "";

                        player.setStats(new accounts.PlayerStats(crates, summons, items,
                                coinsEarned, coinsSpent, shardsEarned, shardsSpent,
                                wooden, silver, gold, diamond, rarity, equipped,
                                potions, weaponsSwapped, legChar, iriChar, iriCharNoPity,
                                legWep, iriWep, consumedPotionsStr));

                        // Ensure lifetime coins and shards earned are at least current wallet + spent
                        if (player.getStats().getCoinsEarned() < player.getCoins() + player.getStats().getCoinsSpent()) {
                            player.getStats().setCoinsEarned(player.getCoins() + player.getStats().getCoinsSpent());
                        }
                        if (player.getStats().getShardsEarned() < player.getShards() + player.getStats().getShardsSpent()) {
                            player.getStats().setShardsEarned(player.getShards() + player.getStats().getShardsSpent());
                        }
                    }
                }
            }
        } catch (IOException e) {
            System.err.println("Error reading player statistics CSV: " + e.getMessage());
        }
    }

    private void savePlayerStatisticsFile() {
        File file = new File(STATISTICS_CSV_PATH);
        ensureParentDir(file);

        try (BufferedWriter writer = new BufferedWriter(new FileWriter(file, false))) {
            writer.write("username,cratesOpened,summonsPerformed,itemsObtained,coinsEarned,coinsSpent,shardsEarned,shardsSpent,woodenCrates,silverCrates,goldCrates,diamondCrates,highestHeroRarity,equipmentEquipped,potionsConsumed,weaponsSwapped,gotLegendaryCharacter,gotIridescentCharacter,gotIridescentCharacterNoPity,gotLegendaryWeapon,gotIridescentWeapon,consumedPotions");
            writer.newLine();
            for (PlayerAcc player : playerList) {
                accounts.PlayerStats st = player.getStats();
                writer.write(player.getUsername() + "," +
                        st.getCratesOpened() + "," +
                        st.getSummonsPerformed() + "," +
                        st.getItemsObtained() + "," +
                        st.getCoinsEarned() + "," +
                        st.getCoinsSpent() + "," +
                        st.getShardsEarned() + "," +
                        st.getShardsSpent() + "," +
                        st.getWoodenCrates() + "," +
                        st.getSilverCrates() + "," +
                        st.getGoldCrates() + "," +
                        st.getDiamondCrates() + "," +
                        st.getHighestHeroRarity() + "," +
                        st.getEquipmentEquipped() + "," +
                        st.getPotionsConsumed() + "," +
                        st.getWeaponsSwapped() + "," +
                        st.isGotLegendaryCharacter() + "," +
                        st.isGotIridescentCharacter() + "," +
                        st.isGotIridescentCharacterNoPity() + "," +
                        st.isGotLegendaryWeapon() + "," +
                        st.isGotIridescentWeapon() + "," +
                        st.getConsumedPotionIdsSerialized());
                writer.newLine();
            }
        } catch (IOException e) {
            System.err.println("Error saving player statistics to CSV: " + e.getMessage());
        }
    }

    private void ensureParentDir(File file) {
        File parentDir = file.getParentFile();
        if (parentDir != null && !parentDir.exists()) {
            parentDir.mkdirs();
        }
    }

    private boolean isNoneOrEmpty(String str) {
        return str == null || str.trim().isEmpty() || str.trim().equalsIgnoreCase("none");
    }

    private int parseIntOrDefault(String value, int defaultValue) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}
