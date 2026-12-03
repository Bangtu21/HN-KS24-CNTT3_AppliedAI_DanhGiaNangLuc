package vn.rikkei.helpdesk.ai;

/**
 * Ngoại lệ nội bộ khi LLM trả về phản hồi HTTP 200 nhưng không trích xuất được nội dung JSON hợp lệ.
 */
class LlmBadOutputException extends RuntimeException {

    LlmBadOutputException(String message) {
        super(message);
    }
}
