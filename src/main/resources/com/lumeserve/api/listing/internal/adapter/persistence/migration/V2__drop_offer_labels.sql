with labels as (
    update listing.offer
    set label_text_id = null
    where label_text_id is not null
    returning account_id, old.label_text_id
)
delete from listing.text
using labels
where text.account_id = labels.account_id
  and text.id = labels.label_text_id;

alter table listing.offer drop column label_text_id;
