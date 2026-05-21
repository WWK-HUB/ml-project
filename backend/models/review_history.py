from dataclasses import dataclass
from datetime import datetime


@dataclass
class ReviewHistory:
    id: int
    mistake_id: int
    review_time: datetime
    result: str
