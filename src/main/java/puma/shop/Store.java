package puma.shop;

/** A physical PUMA store (or the virtual online warehouse WEB). */
public final class Store {
    public static final String ONLINE = "WEB";
    public final String id, name, city, address, phone, hours;
    public final double lat, lng;
    public final String[] services;

    public Store(String id, String name, String city, String address, String phone, String hours,
                 double lat, double lng, String[] services) {
        this.id = id; this.name = name; this.city = city; this.address = address; this.phone = phone;
        this.hours = hours; this.lat = lat; this.lng = lng; this.services = services;
    }

    /** Great-circle distance in km (haversine). */
    public static double km(double lat1, double lng1, double lat2, double lng2) {
        double r = 6371, p1 = Math.toRadians(lat1), p2 = Math.toRadians(lat2);
        double dp = p2 - p1, dl = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2) + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * r * Math.asin(Math.min(1, Math.sqrt(a)));
    }
}
