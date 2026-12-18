/**
 * Brick — Meeting Comments API Client
 */
window.MeetingCommentApi = (function () {
  'use strict';

  return {
    listComments(meetingId, type = 'ALL') {
      return window.Api.get(`/api/meetings/${encodeURIComponent(meetingId)}/comments?type=${encodeURIComponent(type)}`);
    },
    createComment(meetingId, payload) {
      return window.Api.post(`/api/meetings/${encodeURIComponent(meetingId)}/comments`, payload);
    },
    replyToComment(meetingId, commentId, payload) {
      return window.Api.post(`/api/meetings/${encodeURIComponent(meetingId)}/comments/${encodeURIComponent(commentId)}/replies`, payload);
    },
    updateComment(meetingId, commentId, payload) {
      return window.Api.put(`/api/meetings/${encodeURIComponent(meetingId)}/comments/${encodeURIComponent(commentId)}`, payload);
    },
    deleteComment(meetingId, commentId) {
      return window.Api.delete(`/api/meetings/${encodeURIComponent(meetingId)}/comments/${encodeURIComponent(commentId)}`);
    }
  };
})();
