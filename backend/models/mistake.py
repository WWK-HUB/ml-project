from dataclasses import dataclass
from datetime import datetime
from typing import Optional


@dataclass
class Mistake:
    id: int
    notebook_id: int
    title: str
    content: str
    image_path: Optional[str]
    subject: str
    chapter: str
    knowledge_point: str
    error_tags: str
    difficulty: str
    created_at: datetime
    error_count: int
    review_count: int
    last_review_time: Optional[datetime]
    is_favorite: bool = False
