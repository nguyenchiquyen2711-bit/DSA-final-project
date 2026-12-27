package puma.shop;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Locale;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Accounts and login sessions. Passwords are stored only as PBKDF2-HMAC-SHA256 with a random salt. The administrator
 * account comes from configuration (it is never written to the state file); login sessions live in memory only.
 */
public final class Accounts {
    public static final class User {
        public final String id, email, name, role;
        final String hash;
        final long createdAt;
        User(String id, String email, String name, String role, String hash, long createdAt) {
            this.id = id; this.email = email; this.name = name; this.role = role; this.hash = hash; this.createdAt = createdAt;
        }
    }

    /** A successful register/login: the account plus the token of the new session. */
    public static final class Auth {
        public final User user;
        public final String token;
        Auth(User user, String token) { this.user = user; this.token = token; }
    }

    private static final int ITER = 60000;
    private static final SecureRandom RNG = new SecureRandom();
    private static final String DUMMY = hash("not-a-real-password");   // verified when the email is unknown, so timing does not reveal accounts

    private final HashMap<String, User> byEmail = new HashMap<>(), byId = new HashMap<>(), tokens = new HashMap<>();
    private final HashMap<String, long[]> fails = new HashMap<>();     // email -> {failed attempts, locked until (ms)}

    public Accounts(String adminPassword) {
        User a = new User("acc_admin", "admin", "Quản trị viên", "admin", hash(adminPassword), System.currentTimeMillis());
        byEmail.put(a.email, a);
        byId.put(a.id, a);
    }

    private static String hex(byte[] b) { StringBuilder s = new StringBuilder(); for (byte x : b) s.append(String.format("%02x", x)); return s.toString(); }
    private static byte[] unhex(String h) { byte[] b = new byte[h.length() / 2]; for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(h.substring(2 * i, 2 * i + 2), 16); return b; }
    private static String token(int bytes) { byte[] b = new byte[bytes]; RNG.nextBytes(b); return hex(b); }

    private static byte[] pbkdf2(String pw, byte[] salt, int iter) throws Exception {
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(new PBEKeySpec(pw.toCharArray(), salt, iter, 256)).getEncoded();
    }

    static String hash(String pw) {
        try { byte[] salt = new byte[16]; RNG.nextBytes(salt); return ITER + "$" + hex(salt) + "$" + hex(pbkdf2(pw, salt, ITER)); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }

    private static boolean verify(String pw, String stored) {
        try { String[] p = stored.split("\\$"); return MessageDigest.isEqual(pbkdf2(pw, unhex(p[1]), Integer.parseInt(p[0])), unhex(p[2])); }
        catch (Exception e) { return false; }
    }

    private Auth open(User u) { String t = token(24); tokens.put(t, u); return new Auth(u, t); }

    /** @return Auth (a session is opened) or an error message. */
    public synchronized Object register(String name, String email, String password) {
        name = name == null ? "" : name.trim();
        email = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        if (name.isEmpty() || name.length() > 60) return "Vui lòng nhập họ tên (tối đa 60 ký tự).";
        if (email.length() > 120 || !email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) return "Email không hợp lệ.";
        if (password == null || password.length() < 6 || password.length() > 100) return "Mật khẩu cần từ 6 đến 100 ký tự.";
        if (byEmail.containsKey(email)) return "Email này đã được đăng ký.";
        User u = new User("acc_" + token(6), email, name, "customer", hash(password), System.currentTimeMillis());
        byEmail.put(email, u);
        byId.put(u.id, u);
        return open(u);
    }

    /** @return Auth or an error message. Five wrong passwords lock that email for one minute. */
    public synchronized Object login(String email, String password) {
        String key = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        long now = System.currentTimeMillis();
        long[] f = fails.get(key);
        if (f != null && f[1] > now) return "Đăng nhập sai quá nhiều lần. Thử lại sau " + ((f[1] - now) / 1000 + 1) + " giây.";
        User u = byEmail.get(key);
        boolean ok = verify(password == null ? "" : password, u == null ? DUMMY : u.hash) && u != null;
        if (!ok) {
            if (fails.size() > 10000) fails.clear();
            f = fails.computeIfAbsent(key, k -> new long[2]);
            if (++f[0] >= 5) { f[0] = 0; f[1] = now + 60_000; }
            return "Email hoặc mật khẩu không đúng.";
        }
        fails.remove(key);
        return open(u);
    }

    public synchronized User user(String token) { return token == null || token.isEmpty() ? null : tokens.get(token); }
    public synchronized void logout(String token) { if (token != null) tokens.remove(token); }

    public synchronized void dump(StringBuilder b) {
        for (User u : byId.values())
            if (!u.role.equals("admin"))
                b.append("USER\t").append(u.id).append('\t').append(Tsv.esc(u.email)).append('\t').append(Tsv.esc(u.name)).append('\t').append(u.hash).append('\t').append(u.createdAt).append('\n');
    }

    /** USER id email name hash createdAt */
    public synchronized void load(String[] f) {
        String email = Tsv.unesc(f[2]);
        if (byEmail.containsKey(email)) return;
        User u = new User(f[1], email, Tsv.unesc(f[3]), "customer", f[4], Long.parseLong(f[5]));
        byEmail.put(email, u);
        byId.put(u.id, u);
    }
}
