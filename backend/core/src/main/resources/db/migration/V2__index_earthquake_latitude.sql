-- Lets a distance search skip most of the table before doing the exact calculation
CREATE INDEX idx_earthquake_latitude ON earthquake (latitude);
