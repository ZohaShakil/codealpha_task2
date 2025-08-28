/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 */

package com.mycompany.stocktradingapp;

/**
 *
 * @author zohas
 */
  
import java.io.*;
import java.time.LocalDateTime;
import java.util.*;

/** ====== DOMAIN MODELS ====== */

class Stock implements Serializable {
    private final String symbol;
    private final String name;
    private double price;

    public Stock(String symbol, String name, double price) {
        this.symbol = symbol.toUpperCase(Locale.ROOT);
        this.name = name;
        this.price = price;
    }
    public String getSymbol() { return symbol; }
    public String getName() { return name; }
    public double getPrice() { return price; }

    // Random walk price update (±5% typical move, with small noise)
    public void tick(Random r) {
        double pctMove = (r.nextGaussian() * 0.01) + (r.nextDouble() - 0.5) * 0.02; // ~±2% most of the time
        price = Math.max(0.01, price * (1.0 + pctMove));
    }
}

class Market implements Serializable {
    private final Map<String, Stock> stocks = new LinkedHashMap<>();
    private final Random random = new Random();

    public void addStock(Stock s) { stocks.put(s.getSymbol(), s); }
    public Stock get(String symbol) { return stocks.get(symbol.toUpperCase(Locale.ROOT)); }
    public Collection<Stock> all() { return stocks.values(); }

    public void tickAll() {
        for (Stock s : stocks.values()) s.tick(random);
    }

    public void printTable() {
        System.out.println("\n=== MARKET ===");
        System.out.printf("%-8s %-18s %10s%n", "SYMBOL", "NAME", "PRICE");
        for (Stock s : stocks.values()) {
            System.out.printf("%-8s %-18s %10.2f%n", s.getSymbol(), s.getName(), s.getPrice());
        }
    }
}

class Holding implements Serializable {
    String symbol;
    int quantity;
    double avgCost; // average cost per share

    Holding(String symbol) {
        this.symbol = symbol;
        this.quantity = 0;
        this.avgCost = 0.0;
    }

    void buy(int qty, double price) {
        double totalCost = avgCost * quantity + price * qty;
        quantity += qty;
        avgCost = totalCost / quantity;
    }

    // returns realized P/L for the sold shares
    double sell(int qty, double price) {
        if (qty > quantity) throw new IllegalArgumentException("Not enough shares to sell.");
        double realized = (price - avgCost) * qty;
        quantity -= qty;
        if (quantity == 0) avgCost = 0.0;
        return realized;
    }
}

class Transaction implements Serializable {
    enum Type { BUY, SELL }
    final LocalDateTime time;
    final Type type;
    final String symbol;
    final int quantity;
    final double price;

    Transaction(Type type, String symbol, int quantity, double price) {
        this.time = LocalDateTime.now();
        this.type = type;
        this.symbol = symbol;
        this.quantity = quantity;
        this.price = price;
    }

    @Override public String toString() {
        return String.format("%s %s x%d @ %.2f on %s",
                type, symbol, quantity, price, time.toString());
    }
}

class Portfolio implements Serializable {
    private double cash;
    private final Map<String, Holding> holdings = new LinkedHashMap<>();
    private final List<Double> valueHistory = new ArrayList<>(); // portfolio value snapshots

    public Portfolio(double startingCash) { this.cash = startingCash; }

    public double getCash() { return cash; }
    public Map<String, Holding> getHoldings() { return holdings; }
    public List<Double> getValueHistory() { return valueHistory; }

    public void buy(Stock stock, int qty, List<Transaction> txns) {
        double cost = stock.getPrice() * qty;
        if (qty <= 0) throw new IllegalArgumentException("Quantity must be positive.");
        if (cost > cash + 1e-9) throw new IllegalArgumentException("Not enough cash.");
        cash -= cost;

        Holding h = holdings.computeIfAbsent(stock.getSymbol(), Holding::new);
        h.buy(qty, stock.getPrice());

        txns.add(new Transaction(Transaction.Type.BUY, stock.getSymbol(), qty, stock.getPrice()));
    }

    public void sell(Stock stock, int qty, List<Transaction> txns) {
        if (qty <= 0) throw new IllegalArgumentException("Quantity must be positive.");
        Holding h = holdings.get(stock.getSymbol());
        if (h == null || h.quantity < qty) throw new IllegalArgumentException("Not enough shares.");
        double proceeds = stock.getPrice() * qty;
        h.sell(qty, stock.getPrice());
        cash += proceeds;

        if (h.quantity == 0) holdings.remove(stock.getSymbol());
        txns.add(new Transaction(Transaction.Type.SELL, stock.getSymbol(), qty, stock.getPrice()));
    }

    public double totalValue(Market market) {
        double equity = 0.0;
        for (Holding h : holdings.values()) {
            Stock s = market.get(h.symbol);
            if (s != null) equity += h.quantity * s.getPrice();
        }
        return cash + equity;
    }

    public void snapshot(Market market) {
        valueHistory.add(totalValue(market));
    }

    public void printSummary(Market market) {
        System.out.println("\n=== PORTFOLIO ===");
        System.out.printf("Cash: %.2f%n", cash);
        System.out.printf("%-8s %10s %12s %12s%n", "SYMBOL", "QTY", "AVG COST", "MKT VALUE");
        for (Holding h : holdings.values()) {
            Stock s = market.get(h.symbol);
            double mktVal = (s == null ? 0.0 : s.getPrice() * h.quantity);
            System.out.printf("%-8s %10d %12.2f %12.2f%n", h.symbol, h.quantity, h.avgCost, mktVal);
        }
        System.out.printf("Total Portfolio Value: %.2f%n", totalValue(market));
    }

    public void printPerformance() {
        System.out.println("\n=== PERFORMANCE (snapshots) ===");
        if (valueHistory.isEmpty()) {
            System.out.println("No snapshots yet. Use 'Advance Market' or make trades.");
            return;
        }
        double first = valueHistory.get(0);
        for (int i = 0; i < valueHistory.size(); i++) {
            double v = valueHistory.get(i);
            double retPct = ((v - first) / first) * 100.0;
            System.out.printf("#%02d  Value: %.2f  (Change from start: %+6.2f%%)%n", i + 1, v, retPct);
        }
    }
}

class User implements Serializable {
    private final String name;
    private final Portfolio portfolio;
    private final List<Transaction> transactions = new ArrayList<>();

    public User(String name, double startingCash) {
        this.name = name;
        this.portfolio = new Portfolio(startingCash);
    }
    public String getName() { return name; }
    public Portfolio getPortfolio() { return portfolio; }
    public List<Transaction> getTransactions() { return transactions; }

    public void printTransactions() {
        System.out.println("\n=== TRANSACTIONS ===");
        if (transactions.isEmpty()) {
            System.out.println("No transactions yet.");
            return;
        }
        for (Transaction t : transactions) System.out.println(t);
    }
}

/** ====== APP ====== */

public class StockTradingApp {
    private static final Scanner sc = new Scanner(System.in);

    public static void main(String[] args) {
        Market market = seedMarket();
        User user = createOrLoadUser();

        // initial snapshot
        user.getPortfolio().snapshot(market);

        while (true) {
            printMenu();
            String choice = sc.nextLine().trim();
            try {
                switch (choice) {
                    case "1" -> market.printTable();
                    case "2" -> {
                        System.out.print("Symbol to BUY: ");
                        String symB = sc.nextLine().trim().toUpperCase(Locale.ROOT);
                        Stock sb = market.get(symB);
                        if (sb == null) { System.out.println("Unknown symbol."); break; }
                        System.out.print("Quantity: ");
                        int qtyB = Integer.parseInt(sc.nextLine().trim());
                        user.getPortfolio().buy(sb, qtyB, user.getTransactions());
                        System.out.println("Bought successfully.");
                        user.getPortfolio().snapshot(market);
                    }
                    case "3" -> {
                        System.out.print("Symbol to SELL: ");
                        String symS = sc.nextLine().trim().toUpperCase(Locale.ROOT);
                        Stock ss = market.get(symS);
                        if (ss == null) { System.out.println("Unknown symbol."); break; }
                        System.out.print("Quantity: ");
                        int qtyS = Integer.parseInt(sc.nextLine().trim());
                        user.getPortfolio().sell(ss, qtyS, user.getTransactions());
                        System.out.println("Sold successfully.");
                        user.getPortfolio().snapshot(market);
                    }
                    case "4" -> user.getPortfolio().printSummary(market);
                    case "5" -> user.getPortfolio().printPerformance();
                    case "6" -> {
                        market.tickAll();
                        System.out.println("Market advanced one step.");
                        user.getPortfolio().snapshot(market);
                    }
                    case "7" -> user.printTransactions();
                    case "8" -> saveUser(user);
                    case "9" -> {
                        user = loadUserOrWarn(user);
                    }
                    case "0" -> {
                        System.out.println("Goodbye!");
                        return;
                    }
                    default -> System.out.println("Invalid choice.");
                }
            } catch (Exception ex) {
                System.out.println("Error: " + ex.getMessage());
            }
        }
    }

    private static void printMenu() {
        System.out.println("""
                
                ==============================
                STOCK TRADING PLATFORM (Demo)
                ==============================
                1) View Market
                2) Buy
                3) Sell
                4) Portfolio Summary
                5) Portfolio Performance
                6) Advance Market (tick)
                7) View Transactions
                8) Save Portfolio
                9) Load Portfolio
                0) Exit
                Choose: """);
    }

    private static Market seedMarket() {
        Market m = new Market();
        m.addStock(new Stock("AAPL", "Apple", 190.00));
        m.addStock(new Stock("GOOG", "Alphabet", 2800.00));
        m.addStock(new Stock("MSFT", "Microsoft", 380.00));
        m.addStock(new Stock("AMZN", "Amazon", 170.00));
        m.addStock(new Stock("TSLA", "Tesla", 210.00));
        return m;
    }

    private static User createOrLoadUser() {
        System.out.print("Load existing user from file? (y/N): ");
        String ans = sc.nextLine().trim().toLowerCase(Locale.ROOT);
        if (ans.equals("y")) {
            User u = loadUser("user.dat");
            if (u != null) {
                System.out.println("Loaded user: " + u.getName());
                return u;
            } else {
                System.out.println("No save found. Creating new user.");
            }
        }
        System.out.print("Enter your name: ");
        String name = sc.nextLine().trim();
        if (name.isEmpty()) name = "Trader";
        System.out.print("Starting cash (e.g., 10000): ");
        double cash = parseDoubleOrDefault(sc.nextLine(), 10000.0);
        return new User(name, cash);
    }

    private static void saveUser(User user) {
        saveUser(user, "user.dat");
    }

    private static void saveUser(User user, String path) {
        try (ObjectOutputStream out = new ObjectOutputStream(new FileOutputStream(path))) {
            out.writeObject(user);
            System.out.println("Saved to " + path);
        } catch (IOException e) {
            System.out.println("Could not save: " + e.getMessage());
        }
    }

    private static User loadUserOrWarn(User fallback) {
        User u = loadUser("user.dat");
        if (u == null) {
            System.out.println("No saved file found. Using current session.");
            return fallback;
        } else {
            System.out.println("Loaded user: " + u.getName());
            return u;
        }
    }

    private static User loadUser(String path) {
        try (ObjectInputStream in = new ObjectInputStream(new FileInputStream(path))) {
            return (User) in.readObject();
        } catch (IOException | ClassNotFoundException e) {
            return null;
        }
    }

    private static double parseDoubleOrDefault(String s, double def) {
        try { return Double.parseDouble(s.trim()); } catch (Exception e) { return def; }
    }
}

