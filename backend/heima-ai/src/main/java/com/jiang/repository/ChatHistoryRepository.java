package com.jiang.repository;

import java.util.List;

public interface ChatHistoryRepository {
    /*
    * 保存会话记录
    * @param type 业务类型，如：chat、service、pdf
    * @param chatId 会话id
    */
    void save(String type,String chatId);

    /*
     * 保存会话记录
     * @param type 业务类型
     * return 会话id列表
     */
    List<String> getChatIds(String type);
}
