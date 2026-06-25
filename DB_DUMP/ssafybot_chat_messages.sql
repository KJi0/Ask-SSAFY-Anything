-- MySQL dump 10.13  Distrib 8.0.44, for Win64 (x86_64)
--
-- Host: 127.0.0.1    Database: ssafybot
-- ------------------------------------------------------
-- Server version	8.0.44

/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!50503 SET NAMES utf8 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;

--
-- Table structure for table `chat_messages`
--

DROP TABLE IF EXISTS `chat_messages`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `chat_messages` (
  `message_id` bigint NOT NULL AUTO_INCREMENT,
  `session_id` bigint DEFAULT NULL,
  `user_id` varchar(40) COLLATE utf8mb4_unicode_ci NOT NULL,
  `role` enum('USER','MODEL','SYSTEM') COLLATE utf8mb4_unicode_ci NOT NULL,
  `content` text COLLATE utf8mb4_unicode_ci NOT NULL,
  `model_name` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `similarity_score` float DEFAULT NULL,
  `created_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`message_id`),
  KEY `idx_msg_session` (`session_id`),
  KEY `idx_msg_user` (`user_id`),
  KEY `idx_msg_created` (`created_at`),
  CONSTRAINT `fk_msg_session` FOREIGN KEY (`session_id`) REFERENCES `chat_session` (`session_id`) ON DELETE SET NULL,
  CONSTRAINT `fk_msg_user` FOREIGN KEY (`user_id`) REFERENCES `user` (`user_id`)
) ENGINE=InnoDB AUTO_INCREMENT=9 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `chat_messages`
--

LOCK TABLES `chat_messages` WRITE;
/*!40000 ALTER TABLE `chat_messages` DISABLE KEYS */;
INSERT INTO `chat_messages` VALUES (1,1,'70456fd3-4e06-4092-8e00-33ac1dc79f73','USER','싸피 생활규정에 대해 알려줘',NULL,NULL,'2026-05-29 12:13:45.215381'),(2,1,'70456fd3-4e06-4092-8e00-33ac1dc79f73','MODEL','Gemini API 호출에 실패했습니다: 400 API key not valid. Please pass a valid API key. [reason: \"API_KEY_INVALID\"\ndomain: \"googleapis.com\"\nmetadata {\n  key: \"service\"\n  value: \"generativelanguage.googleapis.com\"\n}\n, locale: \"en-US\"\nmessage: \"API key not valid. Please pass a valid API key.\"\n]','gemini-2.5-flash',NULL,'2026-05-29 12:13:47.116660'),(3,1,'70456fd3-4e06-4092-8e00-33ac1dc79f73','USER','싸피 생활규정에 대해 알려줘',NULL,NULL,'2026-05-29 13:20:56.285446'),(4,1,'70456fd3-4e06-4092-8e00-33ac1dc79f73','MODEL','Gemini API 호출에 실패했습니다: 400 API key not valid. Please pass a valid API key. [reason: \"API_KEY_INVALID\"\ndomain: \"googleapis.com\"\nmetadata {\n  key: \"service\"\n  value: \"generativelanguage.googleapis.com\"\n}\n, locale: \"en-US\"\nmessage: \"API key not valid. Please pass a valid API key.\"\n]','gemini-2.5-flash',NULL,'2026-05-29 13:20:57.925418'),(5,1,'70456fd3-4e06-4092-8e00-33ac1dc79f73','USER','싸피 생활규정에 대해 알려줘',NULL,NULL,'2026-05-29 13:30:51.493960'),(6,1,'70456fd3-4e06-4092-8e00-33ac1dc79f73','MODEL','대화 내역에 따르면 싸피의 생활 규정에 대해 명확하게 언급된 내용은 없습니다. 다만, 학습과 관련된 몇 가지 규정이나 평가 방식에 대한 추측성 대화가 있었습니다.\n\n*   **평가 방식**: 시간 초과로 실패할 경우 0점 처리될 수 있다는 의견이 있습니다. 또한, 과목 평가는 학과 규정 수료 기준에 따라 별도로 진행된다는 언급이 있습니다. 최종 평가가 코딩 테스트와 면접으로만 이루어지는지는 확실하지 않다고 합니다.\n*   **학습 자료**: 추천하는 기본서에 대한 질문에, 특정 자료를 기본서로 보면 된다는 답변이 있었습니다.\n*   **지원 관련**: 광주 지역의 추합 발표와 관련하여, 특정 시간대에 문의했을 때 아직 발송 전이며 당일 안으로 발송될 것이라는 답변을 받은 내용이 있습니다.\n\n이 외에 싸피 생활 전반에 대한 구체적인 규정은 대화 내용에서 찾기 어렵습니다.\n\nSource: Talk_2026.4.16 20_21-1.txt, Talk_2026.4.16 20_21-2.txt, Talk_2026.4.16 20_21-3.txt, Talk_2026.4.16 20_21-4.txt, Talk_2026.4.16 20_21-5.txt','gemini-2.5-flash',NULL,'2026-05-29 13:30:58.270808'),(7,2,'70456fd3-4e06-4092-8e00-33ac1dc79f73','USER','합격자들 중 2솔 많아?',NULL,NULL,'2026-05-29 16:08:06.714959'),(8,2,'70456fd3-4e06-4092-8e00-33ac1dc79f73','MODEL','대화 내역에 따르면 합격자들 중 2솔이 얼마나 많은지에 대한 명확한 정보는 없습니다. 다만, 1솔 합격자가 반에 3명 있었다는 언급이 있었으며, 2번 문제를 엉망으로 풀었음에도 합격한 사례도 있었습니다. 또한, 1솔 두 번째 탈락 후 2번 문제로 넘어갔다는 대화도 있었던 것으로 보아 1솔과 2솔의 합격 여부가 직접적으로 연결되지 않을 수도 있음을 추측해 볼 수 있습니다.\n\nSource: Talk_2026.4.16 20_21-1.txt, Talk_2026.4.16 20_21-2.txt, Talk_2026.4.16 20_21-4.txt, Talk_2026.4.16 20_21-5.txt','gemini-2.5-flash-lite',NULL,'2026-05-29 16:08:11.827482');
/*!40000 ALTER TABLE `chat_messages` ENABLE KEYS */;
UNLOCK TABLES;
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;

-- Dump completed on 2026-06-25  9:42:38
