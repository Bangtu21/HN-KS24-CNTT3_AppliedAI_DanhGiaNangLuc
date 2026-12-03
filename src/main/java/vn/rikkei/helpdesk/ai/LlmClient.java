package vn.rikkei.helpdesk.ai;

public interface LlmClient {

    /**
     * Gọi LLM theo giao thức Chat Completions và trả về chuỗi nội dung từ assistant.
     */
    String complete(String systemPrompt, String userPrompt);
}
