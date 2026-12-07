package com.busplanner.model;

/** Mã lý do (reason code) khi một yêu cầu không được phục vụ. */
public enum Reason {
    /** Không có hành trình nào kể cả khi bỏ qua giới hạn ghế (mạng không nối được hoặc hết chuyến). */
    NO_ROUTE,
    /** Có hành trình nếu xe trống, nhưng mọi hành trình khả thi đều đã hết ghế ở ít nhất một đoạn. */
    NO_SEAT,
    /** Trạm đi hoặc trạm đến đang bị đóng. */
    STOP_CLOSED,
    /** Dữ liệu yêu cầu sai (origin == dest, trạm không tồn tại...). */
    INVALID_REQUEST,
    /** Khách đang đi giữa đường thì bị sự cố (trạm đóng/trễ) và không còn phương án tiếp tục. */
    DISRUPTED
}
