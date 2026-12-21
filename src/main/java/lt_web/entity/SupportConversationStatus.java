package lt_web.entity;

public enum SupportConversationStatus {
    OPEN("Đang chờ tiếp nhận"),
    IN_PROGRESS("Đang hỗ trợ"),
    RESOLVED("Đã giải quyết");

    private final String label;

    SupportConversationStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
