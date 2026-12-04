SET NAMES utf8mb4;
USE study_helper;

CREATE TABLE IF NOT EXISTS knowledge_point (
                                               id BIGINT NOT NULL AUTO_INCREMENT,
                                               subject VARCHAR(64) NOT NULL,
    chapter VARCHAR(128) NOT NULL COMMENT '与 question.chapter 对齐',
    code VARCHAR(64) NOT NULL COMMENT '如 JAVA-COLL-02',
    name VARCHAR(128) NOT NULL,
    sort_no INT NOT NULL DEFAULT 0 COMMENT '章内序号 1—4',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_kp (subject, chapter, code),
    KEY idx_subject_chapter (subject, chapter, sort_no)
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识点字典';

CREATE TABLE IF NOT EXISTS question_knowledge_point (
                                                        question_id BIGINT NOT NULL,
                                                        kp_id BIGINT NOT NULL,
                                                        weight DECIMAL(4,2) NOT NULL DEFAULT 1.00,
    PRIMARY KEY (question_id, kp_id),
    KEY idx_kp (kp_id, question_id)
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='题目-知识点关联';

INSERT IGNORE INTO knowledge_point (subject, chapter, code, name, sort_no) VALUES
    ('Java','基础语法','JAVA-BASIC-01','变量与数据类型',1),
    ('Java','基础语法','JAVA-BASIC-02','运算符与表达式',2),
    ('Java','基础语法','JAVA-BASIC-03','流程控制',3),
    ('Java','基础语法','JAVA-BASIC-04','数组与字符串',4),
    ('Java','集合','JAVA-COLL-01','List 与实现类',1),
    ('Java','集合','JAVA-COLL-02','Map 与哈希',2),
    ('Java','集合','JAVA-COLL-03','Set 与去重',3),
    ('Java','集合','JAVA-COLL-04','迭代器与并发修改',4),
    ('MySQL','索引','MYSQL-IDX-01','B+树与页结构',1),
    ('MySQL','索引','MYSQL-IDX-02','最左前缀',2),
    ('MySQL','索引','MYSQL-IDX-03','覆盖索引与回表',3),
    ('MySQL','索引','MYSQL-IDX-04','索引失效场景',4),
    ('Redis','缓存','REDIS-CACHE-01','缓存穿透',1),
    ('Redis','缓存','REDIS-CACHE-02','缓存击穿',2),
    ('Redis','缓存','REDIS-CACHE-03','缓存雪崩',3),
    ('Redis','缓存','REDIS-CACHE-04','缓存与库一致性',4),
    ('Java','并发','JAVA-CONC-01','线程状态与创建',1),
    ('Java','并发','JAVA-CONC-02','synchronized 与锁升级',2),
    ('Java','并发','JAVA-CONC-03','volatile 与内存可见性',3),
    ('Java','并发','JAVA-CONC-04','线程池参数',4);

    INSERT IGNORE INTO question_knowledge_point (question_id, kp_id)
SELECT q.id, kp.id
FROM question q
         JOIN knowledge_point kp
              ON kp.subject = q.subject AND kp.chapter = q.chapter
WHERE kp.sort_no = (q.id MOD 4) + 1;