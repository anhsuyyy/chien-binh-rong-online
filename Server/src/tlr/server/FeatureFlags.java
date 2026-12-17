package tlr.server;

/**
 * Bảng Công Tắc Cô Lập Tính Năng — Chiến Binh Rồng Online (Bản main cơ bản chuẩn).
 *
 * Nguyên tắc chống lỗi chéo (Zero Regression):
 *  - Bản main đầu tiên chỉ bật bộ khung cốt lõi đã kiểm chứng:
 *      + Đăng nhập / Tạo nhân vật (5 nhân vật - 3 hành tinh) & Lưu trữ hồ sơ
 *      + 75 Bản đồ (#1..#75), Cổng di chuyển, Tàu vũ trụ, Phi thuyền Capsule & NPC chuẩn V2
 *      + Mở giới hạn Level (50 -> 60 -> 70 -> 80 MAX tại Quốc Vương Namek #8 Đảo Guru)
 *      + Hệ thống 5 Chỉ Số gốc (HP, KI, Sức đánh, Giáp, Chí mạng: lên 1 cấp tự +1 điểm cả 5 chỉ số + 10 điểm tự do)
 *      + 28 Kỹ năng nhân vật, Đánh quái (luật chênh cấp +-5), Thu hoạch & Ăn Đậu thần, Auto đánh quái cơ bản
 *      + Trang bị 4 món cơ bản (#1 Áo, #2 Quần, #3 Găng, #4 Giày), Rương đồ tại nhà & Cửa hàng cơ bản
 *  - Các hệ thống nâng cao bên dưới được khóa tắt sạch sẽ ở main để mở dần từng mảng trên nhánh feature/* riêng.
 */
public final class FeatureFlags {
    private FeatureFlags() {}

    /** Số ô trang bị mở trên bảng nhân vật (8 ô chuẩn 4x2: Áo, Quần, Găng, Giày, Cải trang, Phụ kiện, Thú cưỡi, Giáp LT). */
    public static final int ACTIVE_EQUIP_SLOTS = 8;

    /** Mở 4 ô trang bị bổ sung (Ô 4 Cải trang, Ô 5 Phụ kiện, Ô 6 Thú cưỡi, Ô 7 Giáp LT / Áo khoác mùa đông) & bật cơ chế lạnh Hành tinh Cold. */
    public static final boolean STRICT_4_EQUIP_SLOTS = false;

    /** Mở 3 ô trang bị mới: Pet bay (#9), Đeo lưng (#10) & Danh hiệu (#12) -> bảng 11 ô 2x6 cuộn dọc (giữ khóa Ô 8, 11 & 13). */
    public static final boolean ENABLE_TITLES_WINGS = true;

    /** Hệ thống Đệ tử chiến đấu (Uub/Pan...) & Hợp thể Lưỡng Long / Bông tai Potara. */
    public static final boolean ENABLE_PETS = true;

    /** Hệ thống Đập đồ tại Bà Hạt Mít (#10), Linh Hồn tại Quốc Vương Namek (#8) & Giáp Luyện Tập NRO tại Mr. Satan (#25). */
    public static final boolean ENABLE_FORGE = true;

    /** Public read-only leaderboard for display name, class, level and tổng Sức mạnh theo EXP tích lũy. */
    public static final boolean ENABLE_PLAYER_POWER_RANKING = true;

    /** Thẻ Trắng Chat Thế Giới góc phải trên (5 Ngọc/lần) & tách riêng dải đen Thông báo hệ thống. */
    public static final boolean ENABLE_WORLD_CHAT_CARD = true;

    /** Hệ thống Bạn bè (cmd=67), Chat riêng (cmd=5, sub=1/9) & Xem thông tin nhân vật liên khu (cmd=53). */
    public static final boolean ENABLE_SOCIAL_FRIENDS_PM = true;

    /** Hệ thống Boss Thế Giới & Tiểu đội (BossAiManager). */
    public static final boolean ENABLE_WORLD_BOSSES = true;

    /** Nhóm 7 Boss giữ Ngọc Rồng Sao Đen (#289..295: Bojack, Super Android 17, Janemba, Golden Frieza, Black Goku, Jiren, Rồng Omega). */
    public static final boolean ENABLE_BLACK_STAR_BOSSES = false;

    /** Nhóm 2 Boss Broly & Broly Vampa (mở đồng bộ khi bật hệ thống Đệ tử ENABLE_PETS). */
    public static final boolean ENABLE_BROLY_BOSSES = true;

    /** Phó bản Doanh Trại Độc Nhãn 7 phòng (DoanhTraiDungeon). */
    public static final boolean ENABLE_DOANH_TRAI = true;

    /** Chuỗi Nhiệm vụ chính tuyến khóa cổng & Nhiệm vụ hàng ngày (QuestManager). */
    public static final boolean ENABLE_STORY_QUESTS = true;

    /** Hệ thống chống spam/flood (IP Auth limit, KryoNet PPS/cooldown, Admin HTTP guard, WsTcpBridge cap, gom ghi đĩa bất đồng bộ). */
    public static final boolean ENABLE_SERVER_ANTI_SPAM = true;

    /** Boss khiêu chiến 1v1 riêng Chương 1 (Tàu Pảy Pảy, Raditz, Yajirobe). */
    public static final boolean ENABLE_PRIVATE_DUEL_BOSS = true;

    /** Cơ chế Máy dò Capsule (#316) & Capsule Kỳ Bí (#505) bên Vùng Tương Lai. */
    public static final boolean ENABLE_MYSTERY_CAPSULE = true;

    /** Khóa dự trữ 3 vùng Endgame Kanassa (#49..#51), Kugan (#57..#59), Vampa (#60..#65) cho bản mở rộng Lv.80 -> Lv.150. */
    public static final boolean ENABLE_ENDGAME_EXPANSION_REGIONS = false;

    /** Tách riêng Boss sự kiện mùa (Võ Sĩ Dracula #212 & Garlic Jr. #190). */
    public static final boolean ENABLE_EVENT_BOSSES = false;

    /** Hệ thống Giao dịch trực tiếp giữa người chơi 0% thuế (cmd=91). */
    public static final boolean ENABLE_PLAYER_TRADE = true;

    /** Hệ thống Bang hội đầy đủ (tạo bang #247, 6 chức vụ, hiến vàng/ngọc, 5 kỹ năng bang, rương/shop/chat/xin đậu bang). */
    public static final boolean ENABLE_CLAN_SYSTEM = true;

    /** Bảng Xếp Hạng trong game (cmd=40: Sức mạnh, Cấp độ, Sức đánh, Phú hộ). */
    public static final boolean ENABLE_IN_GAME_RANKINGS = true;

    /** Hệ thống Hòm Thư & Gửi Thư kèm vật phẩm (cmd=60). */
    public static final boolean ENABLE_MAILBOX = true;

    /** Hệ thống Phúc Lợi 4 Tab (cmd=75 Online, cmd=39 Mốc nạp, cmd=59 Điểm danh, cmd=44 Giftcode). */
    public static final boolean ENABLE_WELFARE = true;

    /** Gọi Rồng Thần ước 7 viên Ngọc Rồng (cmd=24) & Ghép Ngọc Rồng (cmd=66/97/106). */
    public static final boolean ENABLE_SHENRON = true;

    /** Sự kiện Ngọc Rồng Sao Đen hằng ngày 20:00-21:00 trên 7 bản đồ mở (ôm 5p +24h buff Bang). */
    public static final boolean ENABLE_BLACK_STAR_EVENT = true;

    /** Thách đấu PvP 1v1 giữa người chơi (cmd=7). */
    public static final boolean ENABLE_PVP_DUEL = true;

    /** Đại Hội Võ Thuật 7 Vòng tại Trọng Tài (#26, Map #35). */
    public static final boolean ENABLE_MARTIAL_ARTS_ARENA = true;

    /** Hệ thống Tổ Đội tối đa 5 người (tạm khóa theo quyết định thiết kế, ưu tiên Tổ đội Bang). */
    public static final boolean ENABLE_PARTY_TEAM = false;

    /** Công tắc quyền lệnh chat Quản trị (/vang, /ngoc, /boss...): true lúc dev, đặt false khi mở thật để chỉ cho nick trong Server/data/admins.json. */
    public static final boolean ENABLE_ADMIN_COMMANDS_FOR_ALL = true;

    /** Chợ Ký Gửi Offline trang bị/vật phẩm (cmd=33) & cải trang/phụ kiện/thú cưỡi (cmd=111). */
    public static final boolean ENABLE_CONSIGNMENT = true;

    /** Vòng Quay May Mắn 16 ô (cmd=19). */
    public static final boolean ENABLE_LUCKY_WHEEL = true;

    /** Mật Khẩu Cấp 2 bảo vệ giao dịch, gửi thư kèm đồ, ký gửi & đập đồ (cmd=29). */
    public static final boolean ENABLE_PASSWORD2 = true;

    /** 6 Map Hub An Toàn (#76..#81: 3 Trạm Tàu, Siêu Thị, Căn Cứ Tương Lai, Doanh Trại Ma Giới), Đảo Kame 0 quái & Safe Zone >= 500px quanh NPC. */
    public static final boolean ENABLE_HUB_MAPS = true;

    /** Hệ thống Cửa Hàng Bùa chuẩn NRO (#506..#515: 1h / 8h / 1 tháng & Bùa 1h miễn phí hằng ngày tại Bà Hạt Mít #10). */
    public static final boolean ENABLE_CHARM_SHOP = true;

    /** Hệ thống Linh Hồn Cải Trang (#176 Nhân vật, #458 Đệ tử, #457 Đá linh hồn tại Quốc Vương Namek #8). */
    public static final boolean ENABLE_COSTUME_SOUL = true;

    /** Hệ thống Mở rộng Hành trang / Rương đồ (40 -> 80 ô) & Túi đậu thần #244 (20 -> 99 viên trong hành trang). */
    public static final boolean ENABLE_BAG_EXPANSION = true;
}
