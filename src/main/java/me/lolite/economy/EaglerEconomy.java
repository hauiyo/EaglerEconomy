package me.lolite.economy;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.file.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import java.io.*;
import java.util.*;

public final class EaglerEconomy extends JavaPlugin implements Listener, CommandExecutor {
  private File moneyFile, auctionsFile;
  private FileConfiguration money, auctions;
  private final List<ItemStack> catalog = new ArrayList<>();
  private final Map<UUID,Integer> pages = new HashMap<>();
  private final Map<UUID,String> categories = new HashMap<>();
  private final Map<UUID,Integer> auctionPages = new HashMap<>();
  private final String SHOP = ChatColor.DARK_GREEN + "Shop", AH = ChatColor.DARK_PURPLE + "Auction House";
  private final String[] groups = {"All", "Blocks", "Tools", "Combat", "Food", "Materials", "Other"};
  @Override public void onEnable() {
    saveDefaultConfig();
    moneyFile = new File(getDataFolder(),"balances.yml"); auctionsFile = new File(getDataFolder(),"auctions.yml");
    money = YamlConfiguration.loadConfiguration(moneyFile); auctions = YamlConfiguration.loadConfiguration(auctionsFile);
    for (String c : new String[]{"shop","ah","sell","money","pay","baltop"}) getCommand(c).setExecutor(this);
    getServer().getPluginManager().registerEvents(this,this);
    for (Material m : Material.values()) {
      if (m == Material.AIR || m.name().startsWith("LEGACY_") || m.name().contains("COMMAND") || m.name().contains("STRUCTURE") || m.name().contains("BARRIER")) continue;
      int max = variants(m);
      for (int d=0; d<max; d++) { ItemStack i = new ItemStack(m,1,(short)d); if (i.getType()!=Material.AIR) catalog.add(i); }
    }
    getLogger().info("Catalog: " + catalog.size() + " items and variants");
  }
  private int variants(Material m) {
    switch(m.name()) {
      case "WOOL": case "STAINED_GLASS": case "STAINED_GLASS_PANE": case "STAINED_CLAY": case "CARPET": case "CONCRETE": case "CONCRETE_POWDER": case "INK_SACK": return 16;
      case "LOG": case "LEAVES": case "SAPLING": case "WOOD": return 4;
      case "LOG_2": case "LEAVES_2": return 2;
      case "STONE": return 7;
      case "DIRT": return 3;
      case "SAND": return 2;
      case "MONSTER_EGG": return 6;
      case "SMOOTH_BRICK": return 4;
      case "PRISMARINE": return 3;
      case "QUARTZ_BLOCK": return 3;
      case "COAL": return 2;
      case "RAW_FISH": case "COOKED_FISH": return 4;
      default: return 1;
    }
  }
  private void save(FileConfiguration cfg, File f) { try {cfg.save(f);} catch(IOException e) {getLogger().severe("Cannot save " + f.getName()+": "+e.getMessage());} }
  private String key(Player p) {return "balances."+p.getUniqueId();}
  private double balance(Player p) { if (!money.contains(key(p))) {money.set(key(p),getConfig().getDouble("starting-balance",1000)); save(money,moneyFile);} return money.getDouble(key(p)); }
  private void setBalance(Player p,double v) {money.set(key(p),Math.round(v*100.0)/100.0); money.set("names."+p.getUniqueId(),p.getName()); save(money,moneyFile);}
  private double price(ItemStack i) {return Math.max(0.01,getConfig().getDouble("prices."+i.getType().name()+"."+i.getDurability(),getConfig().getDouble("prices."+i.getType().name(),getConfig().getDouble("buy-price-default",100))));}
  private String label(ItemStack i) {return i.getType().name().replace('_',' ') + (i.getDurability()>0?" #"+i.getDurability():"");}
  private ItemStack button(Material m,String title,String... lore) {ItemStack i=new ItemStack(m); ItemMeta meta=i.getItemMeta(); meta.setDisplayName(ChatColor.GOLD+title); meta.setLore(Arrays.asList(lore)); i.setItemMeta(meta); return i;}
  private String category(ItemStack i) {
    String n=i.getType().name();
    if(n.contains("SWORD")||n.contains("HELMET")||n.contains("CHESTPLATE")||n.contains("LEGGINGS")||n.contains("BOOTS")||n.contains("BOW")||n.contains("ARROW")||n.contains("SHIELD"))return "Combat";
    if(n.contains("PICKAXE")||n.contains("SPADE")||n.contains("AXE")||n.contains("HOE")||n.contains("SHEARS")||n.contains("FISHING_ROD"))return "Tools";
    if(n.contains("APPLE")||n.contains("BREAD")||n.contains("MEAT")||n.contains("PORK")||n.contains("BEEF")||n.contains("CHICKEN")||n.contains("FISH")||n.contains("CARROT")||n.contains("POTATO")||n.contains("MELON")||n.contains("CAKE")||n.contains("COOKIE")||n.contains("SOUP"))return "Food";
    if(n.contains("INGOT")||n.contains("DIAMOND")||n.contains("EMERALD")||n.contains("DUST")||n.contains("COAL")||n.contains("IRON")||n.contains("GOLD")||n.contains("QUARTZ"))return "Materials";
    if(i.getType().isBlock())return "Blocks";
    return "Other";
  }
  private void shop(Player p,int page,String group) {
    List<ItemStack> items=new ArrayList<>(); for(ItemStack i:catalog) if(group.equals("All")||category(i).equals(group))items.add(i);
    int max=Math.max(0,(items.size()-1)/45); page=Math.max(0,Math.min(max,page)); pages.put(p.getUniqueId(),page); categories.put(p.getUniqueId(),group);
    Inventory inv=Bukkit.createInventory(null,54,SHOP);
    for(int j=0;j<45&&page*45+j<items.size();j++) {ItemStack i=items.get(page*45+j).clone(); ItemMeta meta=i.getItemMeta(); if(meta==null)continue; meta.setLore(Arrays.asList(ChatColor.GREEN+"Buy: $"+price(i),ChatColor.GRAY+"Click to buy one")); i.setItemMeta(meta); inv.setItem(j,i);}
    inv.setItem(45,button(Material.ARROW,"Previous")); inv.setItem(49,button(Material.BOOK,"Category: "+group,ChatColor.GRAY+"Click to change category")); inv.setItem(53,button(Material.ARROW,"Next",ChatColor.GRAY+"Page "+(page+1)+" / "+(max+1))); p.openInventory(inv);
  }
  private List<String> auctionIds() {List<String> ids=new ArrayList<>(); if(auctions.isConfigurationSection("listings"))ids.addAll(auctions.getConfigurationSection("listings").getKeys(false)); Collections.sort(ids);return ids;}
  private void ah(Player p,int page) {
    List<String> ids=auctionIds(); int max=Math.max(0,(ids.size()-1)/45); page=Math.max(0,Math.min(max,page)); auctionPages.put(p.getUniqueId(),page);
    Inventory inv=Bukkit.createInventory(null,54,AH);
    for(int j=0;j<45&&page*45+j<ids.size();j++) {String id=ids.get(page*45+j);ItemStack i=auctions.getItemStack("listings."+id+".item");if(i==null)continue;i=i.clone();ItemMeta meta=i.getItemMeta();if(meta==null)continue;List<String> lore=meta.hasLore()?new ArrayList<>(meta.getLore()):new ArrayList<>();lore.add(ChatColor.GREEN+"Price: $"+auctions.getDouble("listings."+id+".price"));lore.add(ChatColor.YELLOW+"Seller: "+auctions.getString("listings."+id+".sellerName"));lore.add(ChatColor.GRAY+"Click to purchase");meta.setLore(lore);i.setItemMeta(meta);inv.setItem(j,i);}
    inv.setItem(45,button(Material.ARROW,"Previous"));inv.setItem(49,button(Material.PAPER,"/ah sell <price> to list your held item"));inv.setItem(53,button(Material.ARROW,"Next"));p.openInventory(inv);
  }
  private boolean valid(ItemStack i) {return i!=null&&i.getType()!=Material.AIR&&i.getAmount()>0;}
  private void msg(Player p,String s){p.sendMessage(ChatColor.GREEN+"[Economy] "+ChatColor.WHITE+s);}
  private Double amount(String s){try{double v=Double.parseDouble(s);return Double.isFinite(v)&&v>0&&v<=1000000000000d?Math.round(v*100)/100.0:null;}catch(Exception e){return null;}}
  @Override public boolean onCommand(CommandSender sender,Command cmd,String alias,String[] args) {
    if(!(sender instanceof Player)){sender.sendMessage("Players only");return true;}Player p=(Player)sender;String c=cmd.getName();
    if(c.equals("money")){msg(p,"Balance: $"+balance(p));return true;}
    if(c.equals("shop")){shop(p,0,"All");return true;}
    if(c.equals("ah")) {
      if(args.length==0){ah(p,0);return true;}
      if(args.length==2&&args[0].equalsIgnoreCase("sell")) {Double v=amount(args[1]);ItemStack hand=p.getInventory().getItemInMainHand();if(v==null||!valid(hand)){msg(p,"Hold an item and use /ah sell <positive price>");return true;}
        String id=UUID.randomUUID().toString();String path="listings."+id;auctions.set(path+".item",hand.clone());auctions.set(path+".seller",p.getUniqueId().toString());auctions.set(path+".sellerName",p.getName());auctions.set(path+".price",v);save(auctions,auctionsFile);p.getInventory().setItemInMainHand(null);msg(p,"Auction listed for $"+v);return true;}
      msg(p,"Use /ah or /ah sell <price>");return true;
    }
    if(c.equals("sell")){boolean all=args.length>0&&args[0].equalsIgnoreCase("all");double earned=0;int count=0;ItemStack[] inv=p.getInventory().getStorageContents();for(int slot=0;slot<inv.length;slot++){ItemStack i=inv[slot];if(!valid(i)||!catalogMatch(i)||i.hasItemMeta()&&(i.getItemMeta().hasEnchants()||i.getItemMeta().hasDisplayName()))continue;if(!all&&slot!=p.getInventory().getHeldItemSlot())continue;earned+=price(i)*getConfig().getDouble("sell-price-ratio",0.5)*i.getAmount();count+=i.getAmount();inv[slot]=null;}p.getInventory().setStorageContents(inv);if(count>0)setBalance(p,balance(p)+earned);msg(p,"Sold "+count+" items for $"+Math.round(earned*100)/100.0);return true;}
    if(c.equals("pay")){if(args.length!=2){msg(p,"Use /pay <online player> <amount>");return true;}Player to=Bukkit.getPlayerExact(args[0]);Double v=amount(args[1]);if(to==null||to.equals(p)||v==null||balance(p)<v){msg(p,"Invalid player, amount, or insufficient funds");return true;}setBalance(p,balance(p)-v);setBalance(to,balance(to)+v);msg(p,"Paid $"+v+" to "+to.getName());msg(to,"Received $"+v+" from "+p.getName());return true;}
    if(c.equals("baltop")){List<String> ids=new ArrayList<>();if(money.isConfigurationSection("balances"))ids.addAll(money.getConfigurationSection("balances").getKeys(false));ids.sort((a,b)->Double.compare(money.getDouble("balances."+b),money.getDouble("balances."+a)));msg(p,"Top balances:");for(int j=0;j<Math.min(10,ids.size());j++)msg(p,(j+1)+". "+money.getString("names."+ids.get(j),ids.get(j))+": $"+money.getDouble("balances."+ids.get(j)));return true;}
    return true;
  }
  private boolean canFit(Player p,ItemStack item) {
    int remaining=item.getAmount();
    for(ItemStack slot:p.getInventory().getStorageContents()) {
      if(slot==null||slot.getType()==Material.AIR) remaining-=item.getMaxStackSize();
      else if(slot.isSimilar(item)) remaining-=Math.max(0,slot.getMaxStackSize()-slot.getAmount());
      if(remaining<=0)return true;
    }
    return false;
  }
  private boolean catalogMatch(ItemStack i){for(ItemStack c:catalog)if(c.getType()==i.getType()&&c.getDurability()==i.getDurability())return true;return false;}
  @EventHandler public void click(InventoryClickEvent e) {
    if(!(e.getWhoClicked() instanceof Player))return;Player p=(Player)e.getWhoClicked();String title=e.getView().getTitle();if(!title.equals(SHOP)&&!title.equals(AH))return;e.setCancelled(true);if(e.getRawSlot()<0||e.getRawSlot()>=54)return;
    int slot=e.getRawSlot();if(title.equals(SHOP)) {int page=pages.getOrDefault(p.getUniqueId(),0);String group=categories.getOrDefault(p.getUniqueId(),"All");if(slot==45){shop(p,page-1,group);return;}if(slot==53){shop(p,page+1,group);return;}if(slot==49){int idx=Arrays.asList(groups).indexOf(group);shop(p,0,groups[(idx+1)%groups.length]);return;}if(slot>=45)return;
      List<ItemStack> items=new ArrayList<>();for(ItemStack i:catalog)if(group.equals("All")||category(i).equals(group))items.add(i);int idx=page*45+slot;if(idx>=items.size())return;ItemStack i=items.get(idx).clone();double cost=price(i);if(balance(p)<cost){msg(p,"Not enough money ($"+cost+")");return;}if(!canFit(p,i)){msg(p,"Make room in your inventory");return;}p.getInventory().addItem(i);setBalance(p,balance(p)-cost);msg(p,"Bought "+label(i)+" for $"+cost);return;}
    int page=auctionPages.getOrDefault(p.getUniqueId(),0);if(slot==45){ah(p,page-1);return;}if(slot==53){ah(p,page+1);return;}if(slot>=45)return;List<String> ids=auctionIds();int idx=page*45+slot;if(idx>=ids.size())return;String id=ids.get(idx),path="listings."+id;ItemStack item=auctions.getItemStack(path+".item");double cost=auctions.getDouble(path+".price");String seller=auctions.getString(path+".seller");if(!valid(item)||cost<=0)return;if(p.getUniqueId().toString().equals(seller)){msg(p,"You cannot buy your own listing");return;}if(balance(p)<cost){msg(p,"Not enough money");return;}if(!canFit(p,item)){msg(p,"Make room in your inventory");return;}p.getInventory().addItem(item.clone());setBalance(p,balance(p)-cost);String sellerKey="balances."+seller;auctions.set(path,null);money.set(sellerKey,money.getDouble(sellerKey,getConfig().getDouble("starting-balance",1000))+cost);save(money,moneyFile);save(auctions,auctionsFile);msg(p,"Auction purchased for $"+cost);ah(p,page);
  }
  @EventHandler public void drag(InventoryDragEvent e){String title=e.getView().getTitle();if(title.equals(SHOP)||title.equals(AH))e.setCancelled(true);}
}
